package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.annotation.PreDestroy;
import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.soutenance.DestinatairesConvocations.Destinataire;
import td.insta.pfe.soutenance.ModelesConvocations.Contexte;
import td.insta.pfe.soutenance.ModelesConvocations.Message;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Envoie les convocations, un message après l'autre, sur un fil qui leur est propre (US-78) : un
 * long envoi ne retarde ni un lien de mot de passe ni les autres e-mails. Chaque message a ses
 * propres transactions de lecture et d'écriture de son état ; un message refusé ou bloqué jusqu'au
 * délai du serveur SMTP n'arrête pas les suivants. Un seul fil : deux traitements du même envoi
 * ne tournent jamais en même temps, et le second ne trouve plus rien « à envoyer ».
 *
 * <p>US-79 : il envoie aussi les avis de retrait d'une publication, à partir des seules lignes de
 * l'envoi, de sa filière et de sa date de publication : le planning a pu changer ou disparaître.
 */
@Component
class ExpediteurConvocations {

    private static final Logger LOG = LoggerFactory.getLogger(ExpediteurConvocations.class);

    private final EnvoiConvocationsRepository envois;
    private final ConvocationRepository convocations;
    private final PlanningRepository plannings;
    private final FiliereRepository filieres;
    private final CourrielService courriels;
    private final EnvoisEnCours enCours;
    private final TransactionTemplate transaction;
    private final String urlPublique;
    private final ExecutorService fil = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("convocations-", 0).daemon(true).factory());

    ExpediteurConvocations(EnvoiConvocationsRepository envois, ConvocationRepository convocations,
            PlanningRepository plannings, FiliereRepository filieres, CourrielService courriels,
            EnvoisEnCours enCours, PlatformTransactionManager transactions,
            @Value("${app.url-publique}") String urlPublique) {
        this.envois = envois;
        this.convocations = convocations;
        this.plannings = plannings;
        this.filieres = filieres;
        this.courriels = courriels;
        this.enCours = enCours;
        this.transaction = new TransactionTemplate(transactions);
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    /**
     * Marque l'envoi en cours dès maintenant, dans la transaction qui l'a créé ou repris, puis le
     * lance si elle est validée. Si elle échoue, rien ne part et la marque est retirée. Sert aux
     * convocations (US-78) comme aux avis de retrait (US-79).
     */
    void lancerApresValidation(Long envoiId) {
        if (!enCours.prendre(envoiId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "L'envoi des convocations est encore en cours : attendez qu'il se termine.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    lancer(envoiId);
                } else {
                    enCours.retirer(envoiId);
                }
            }
        });
    }

    /** Lance le traitement de l'envoi sur le fil des convocations ; il est marqué en cours jusqu'à la fin. */
    void lancer(Long envoiId) {
        try {
            fil.execute(() -> {
                try {
                    traiter(envoiId);
                } catch (RuntimeException e) {
                    LOG.error("Envoi de convocations {} interrompu : {}", envoiId, e.getClass().getSimpleName());
                } finally {
                    enCours.retirer(envoiId);
                }
            });
        } catch (RejectedExecutionException e) {
            enCours.retirer(envoiId);
            LOG.error("Envoi de convocations {} non lancé : le serveur s'arrête.", envoiId);
        }
    }

    @PreDestroy
    void arreter() {
        fil.shutdownNow();
    }

    /** Un message prêt à partir, avec la ligne dont il change l'état. */
    private record APartir(Long convocationId, String adresse, Message message) {
    }

    /** Envoie chaque message « à envoyer » de cet envoi, puis enregistre s'il a été accepté. */
    void traiter(Long envoiId) {
        List<APartir> messages = transaction.execute(t -> preparer(envoiId));
        int acceptees = 0;
        for (APartir m : messages) {
            boolean accepte;
            try {
                accepte = courriels.tenter(m.adresse(), m.message().objet(), m.message().texte());
            } catch (RuntimeException e) {
                LOG.error("Échec de l'envoi de la convocation {} : {}", m.convocationId(), e.getClass().getSimpleName());
                accepte = false;
            }
            boolean resultat = accepte;
            transaction.executeWithoutResult(t -> convocations.findById(m.convocationId())
                    .ifPresent(c -> c.resultat(resultat)));
            acceptees += accepte ? 1 : 0;
        }
        LOG.info("Envoi de convocations {} : {} message(s) accepté(s) par le serveur de messagerie, {} échec(s).",
                envoiId, acceptees, messages.size() - acceptees);
    }

    private List<APartir> preparer(Long envoiId) {
        EnvoiConvocations envoi = envois.findById(envoiId).orElse(null);
        if (envoi == null) {
            return List.of();
        }
        return envoi.getNature() == NatureEnvoi.RETRAIT ? avisDeRetrait(envoi) : convocations(envoi);
    }

    private List<APartir> convocations(EnvoiConvocations envoi) {
        Planning planning = envoi.getPlanningId() == null ? null
                : plannings.findById(envoi.getPlanningId()).orElse(null);
        if (planning == null) {
            return List.of();
        }
        Map<Long, Destinataire> parPersonne = DestinatairesConvocations.de(planning).stream()
                .collect(Collectors.toMap(d -> d.personne().getId(), Function.identity()));
        Map<Long, Instant> remplace = convocationsPrecedentes(envoi);
        Contexte ctx = contexte(planning);
        List<APartir> messages = new ArrayList<>();
        for (Convocation c : envoi.getConvocations()) {
            if (c.getStatut() != StatutConvocation.A_ENVOYER) {
                continue;
            }
            Utilisateur u = c.getDestinataire();
            Destinataire d = parPersonne.get(u.getId());
            if (!u.isActif()) {
                c.nonConvoque();
            } else if (d == null) {
                c.resultat(false);
            } else {
                messages.add(new APartir(c.getId(), u.getEmail(), ModelesConvocations.message(d, ctx,
                        u.getDerniereConnexion() == null, remplace.get(u.getId()))));
            }
        }
        return messages;
    }

    /**
     * US-79 : qui avait été notifié d'une convocation, hors avis aux non placés, lors de la
     * dernière publication retirée qui en avait envoyé ; avec la date de cet envoi.
     */
    private Map<Long, Instant> convocationsPrecedentes(EnvoiConvocations envoi) {
        return envois.findByFiliereIdAndAnneeIdAndNatureOrderByPublicationDuDesc(envoi.getFiliereId(),
                envoi.getAnneeId(), NatureEnvoi.CONVOCATION).stream()
                .filter(e -> e.getPublicationDu().isBefore(envoi.getPublicationDu())).findFirst()
                .map(precedent -> precedent.getConvocations().stream()
                        .filter(c -> c.getNotifieLe() != null && c.getType() != TypeConvocation.AVIS)
                        .collect(Collectors.toMap(c -> c.getDestinataire().getId(), c -> precedent.getEnvoyeLe())))
                .orElse(Map.of());
    }

    /** US-79 : l'avis de retrait, tiré des lignes de l'envoi et de la convocation qu'il annule. */
    private List<APartir> avisDeRetrait(EnvoiConvocations envoi) {
        Filiere filiere = filieres.findById(envoi.getFiliereId()).orElse(null);
        if (filiere == null) {
            return List.of();
        }
        Map<Long, StatutConvocation> convocation = envois.findByFiliereIdAndAnneeIdAndPublicationDuAndNature(
                envoi.getFiliereId(), envoi.getAnneeId(), envoi.getPublicationDu(), NatureEnvoi.CONVOCATION)
                .map(e -> e.getConvocations().stream().collect(Collectors.toMap(c -> c.getDestinataire().getId(),
                        Convocation::getStatut)))
                .orElse(Map.of());
        Contexte ctx = contexte(filiere, envoi.getPublicationDu());
        List<APartir> messages = new ArrayList<>();
        for (Convocation c : envoi.getConvocations()) {
            if (c.getStatut() != StatutConvocation.A_ENVOYER) {
                continue;
            }
            Utilisateur u = c.getDestinataire();
            if (!u.isActif()) {
                c.nonConvoque();
            } else {
                messages.add(new APartir(c.getId(), u.getEmail(), ModelesConvocations.retrait(u, c.getType(), ctx,
                        convocation.get(u.getId()) == StatutConvocation.ACCEPTEE)));
            }
        }
        return messages;
    }

    Contexte contexte(Planning planning) {
        return contexte(planning.getFiliere(), planning.getPublieLe());
    }

    /** Le responsable n'est nommé que s'il est actif ; sinon les messages renvoient vers l'administration. */
    Contexte contexte(Filiere f, Instant publieLe) {
        Utilisateur responsable = f.getResponsable();
        return new Contexte(f.getCode(), f.getNom(), publieLe,
                responsable != null && responsable.isActif() ? PlanningDtos.nom(responsable) : null, urlPublique);
    }
}
