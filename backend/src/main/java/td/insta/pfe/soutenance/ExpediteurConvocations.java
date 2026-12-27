package td.insta.pfe.soutenance;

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
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.annotation.PreDestroy;
import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.soutenance.DestinatairesConvocations.Destinataire;
import td.insta.pfe.soutenance.ModelesConvocations.Contexte;
import td.insta.pfe.soutenance.ModelesConvocations.Message;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Envoie les convocations, un message après l'autre, sur un fil qui leur est propre (US-78) : un
 * long envoi ne retarde ni un lien de mot de passe ni les autres e-mails. Chaque message a ses
 * propres transactions de lecture et d'écriture de son état ; un message refusé ou bloqué jusqu'au
 * délai du serveur SMTP n'arrête pas les suivants. Un seul fil : deux traitements du même envoi
 * ne tournent jamais en même temps, et le second ne trouve plus rien « à envoyer ».
 */
@Component
class ExpediteurConvocations {

    private static final Logger LOG = LoggerFactory.getLogger(ExpediteurConvocations.class);

    private final EnvoiConvocationsRepository envois;
    private final ConvocationRepository convocations;
    private final PlanningRepository plannings;
    private final CourrielService courriels;
    private final EnvoisEnCours enCours;
    private final TransactionTemplate transaction;
    private final String urlPublique;
    private final ExecutorService fil = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("convocations-", 0).daemon(true).factory());

    ExpediteurConvocations(EnvoiConvocationsRepository envois, ConvocationRepository convocations,
            PlanningRepository plannings, CourrielService courriels, EnvoisEnCours enCours,
            PlatformTransactionManager transactions, @Value("${app.url-publique}") String urlPublique) {
        this.envois = envois;
        this.convocations = convocations;
        this.plannings = plannings;
        this.courriels = courriels;
        this.enCours = enCours;
        this.transaction = new TransactionTemplate(transactions);
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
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
        Planning planning = envoi == null || envoi.getPlanningId() == null ? null
                : plannings.findById(envoi.getPlanningId()).orElse(null);
        if (planning == null) {
            return List.of();
        }
        Map<Long, Destinataire> parPersonne = DestinatairesConvocations.de(planning).stream()
                .collect(Collectors.toMap(d -> d.personne().getId(), Function.identity()));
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
                messages.add(new APartir(c.getId(), u.getEmail(),
                        ModelesConvocations.message(d, ctx, u.getDerniereConnexion() == null)));
            }
        }
        return messages;
    }

    Contexte contexte(Planning planning) {
        Filiere f = planning.getFiliere();
        Utilisateur responsable = f.getResponsable();
        return new Contexte(f.getCode(), f.getNom(), planning.getPublieLe(),
                responsable != null && responsable.isActif() ? PlanningDtos.nom(responsable) : null, urlPublique);
    }
}
