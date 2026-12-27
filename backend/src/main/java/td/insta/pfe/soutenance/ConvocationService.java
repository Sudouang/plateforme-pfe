package td.insta.pfe.soutenance;

import static td.insta.pfe.soutenance.AjustementsPlanning.conflit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.soutenance.ConvocationsDtos.Apercu;
import td.insta.pfe.soutenance.ConvocationsDtos.DemandeConvocations;
import td.insta.pfe.soutenance.ConvocationsDtos.EnvoiVue;
import td.insta.pfe.soutenance.ConvocationsDtos.EtatConvocations;
import td.insta.pfe.soutenance.DestinatairesConvocations.Destinataire;
import td.insta.pfe.soutenance.EvenementsConvocations.ConvocationNotifiee;
import td.insta.pfe.soutenance.ModelesConvocations.Avis;
import td.insta.pfe.soutenance.ModelesConvocations.Contexte;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-78 : envoi des convocations d'un planning publié, sur demande du responsable de filière ou de
 * l'administrateur (H-27). Un envoi par publication : chaque personne y a une ligne avec l'état de son
 * message. La demande enregistre les lignes et les notifications dans l'application ; les e-mails
 * partent après la validation, sur le fil des convocations. La reprise ne renvoie que les messages en
 * échec, restés à envoyer, ou d'un compte réactivé depuis ; jamais un message déjà accepté.
 *
 * <p>Deux demandes simultanées sont mises en file par un verrou sur la ligne du planning ; la contrainte
 * d'unicité de la table garde la règle si ce verrou manquait.
 */
@Service
public class ConvocationService {

    private static final Logger LOG = LoggerFactory.getLogger(ConvocationService.class);

    private final PlanningRepository plannings;
    private final EnvoiConvocationsRepository envois;
    private final UtilisateurRepository utilisateurs;
    private final PerimetreFilieres perimetre;
    private final ExpediteurConvocations expediteur;
    private final EnvoisEnCours enCours;
    private final ApplicationEventPublisher evenements;
    private final EntityManager entityManager;

    ConvocationService(PlanningRepository plannings, EnvoiConvocationsRepository envois,
            UtilisateurRepository utilisateurs, PerimetreFilieres perimetre, ExpediteurConvocations expediteur,
            EnvoisEnCours enCours, ApplicationEventPublisher evenements, EntityManager entityManager) {
        this.plannings = plannings;
        this.envois = envois;
        this.utilisateurs = utilisateurs;
        this.perimetre = perimetre;
        this.expediteur = expediteur;
        this.enCours = enCours;
        this.evenements = evenements;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public EtatConvocations etat(Long utilisateurId, Long planningId) {
        Planning planning = planning(utilisateurId, planningId);
        return etat(planning, envoiActuel(planning));
    }

    @Transactional
    public EtatConvocations envoyer(Long utilisateurId, Long planningId, DemandeConvocations demande) {
        Planning planning = planning(utilisateurId, planningId);
        entityManager.lock(planning, LockModeType.PESSIMISTIC_WRITE);
        if (!planning.estPublie()) {
            throw conflit("Les convocations ne partent que d'un planning publié : publiez d'abord le planning de "
                    + planning.getFiliere().getCode() + ".");
        }
        EnvoiConvocations existant = envoiActuel(planning);
        if (existant != null) {
            throw conflit("Les convocations de " + planning.getFiliere().getCode() + " ont déjà été envoyées par "
                    + PlanningDtos.nom(existant.getEnvoyePar()) + " le " + Formats.date(existant.getEnvoyeLe()
                            .atZone(Fuseau.TCHAD).toLocalDate()) + " à " + AjustementsPlanning.heure(existant
                                    .getEnvoyeLe()) + AjustementsPlanning.RECHARGE);
        }
        if (demande.version() != planning.getVersion()) {
            throw conflit("Le planning a changé depuis son affichage" + AjustementsPlanning.RECHARGE);
        }
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        EnvoiConvocations envoi = new EnvoiConvocations(planning, auteur);
        List<Destinataire> destinataires = DestinatairesConvocations.de(planning);
        destinataires.forEach(d -> envoi.ajouter(d.personne(), d.type()));
        envois.saveAndFlush(envoi);
        notifier(planning, envoi, destinataires);
        lancerApresValidation(envoi.getId());
        LOG.info("Envoi de convocations {} demandé pour le planning {} : {} personne(s).", envoi.getId(),
                planning.getId(), destinataires.size());
        return etat(planning, envoi);
    }

    @Transactional
    public EtatConvocations reprendre(Long utilisateurId, Long planningId) {
        Planning planning = planning(utilisateurId, planningId);
        entityManager.lock(planning, LockModeType.PESSIMISTIC_WRITE);
        EnvoiConvocations envoi = envoiActuel(planning);
        if (envoi == null) {
            throw conflit("Les convocations de ce planning n'ont pas encore été envoyées" + AjustementsPlanning.RECHARGE);
        }
        if (enCours.contient(envoi.getId())) {
            throw conflit("L'envoi des convocations est encore en cours : attendez qu'il se termine pour reprendre "
                    + "les messages manquants.");
        }
        List<Convocation> aReprendre = envoi.getConvocations().stream().filter(c -> switch (c.getStatut()) {
            case A_ENVOYER, ECHEC, NON_CONVOQUE -> c.getDestinataire().isActif();
            case ACCEPTEE -> false;
        }).toList();
        if (aReprendre.isEmpty()) {
            throw conflit("Aucun message à reprendre : chaque convocation a été acceptée par le serveur de messagerie, "
                    + "ou le compte de la personne est toujours désactivé.");
        }
        aReprendre.forEach(Convocation::aEnvoyer);
        Set<Long> ids = aReprendre.stream().map(c -> c.getDestinataire().getId()).collect(Collectors.toSet());
        notifier(planning, envoi, DestinatairesConvocations.de(planning).stream()
                .filter(d -> ids.contains(d.personne().getId())).toList());
        lancerApresValidation(envoi.getId());
        LOG.info("Reprise de l'envoi de convocations {} : {} message(s).", envoi.getId(), aReprendre.size());
        return etat(planning, envoi);
    }

    /** Une notification par personne active qui n'en a pas encore eu pour cet envoi. */
    private void notifier(Planning planning, EnvoiConvocations envoi, List<Destinataire> destinataires) {
        Map<Long, Convocation> lignes = envoi.getConvocations().stream()
                .collect(Collectors.toMap(c -> c.getDestinataire().getId(), Function.identity()));
        Contexte ctx = expediteur.contexte(planning);
        for (Destinataire d : destinataires) {
            Convocation c = lignes.get(d.personne().getId());
            if (c != null && c.getNotifieLe() == null && d.personne().isActif()) {
                Avis avis = ModelesConvocations.avis(d, ctx);
                evenements.publishEvent(new ConvocationNotifiee(d.personne().getEmail(), avis.titre(), avis.message()));
                c.notifiee();
            }
        }
    }

    /**
     * Marque l'envoi en cours dès maintenant, pour qu'une reprise soit refusée, puis lance les e-mails
     * si la transaction est validée. Si elle échoue, rien ne part et la marque est retirée.
     */
    private void lancerApresValidation(Long envoiId) {
        if (!enCours.prendre(envoiId)) {
            throw conflit("L'envoi des convocations est encore en cours : attendez qu'il se termine.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    expediteur.lancer(envoiId);
                } else {
                    enCours.retirer(envoiId);
                }
            }
        });
    }

    private Planning planning(Long utilisateurId, Long planningId) {
        Planning planning = plannings.findById(planningId).orElseThrow(() -> conflit(
                "Ce planning n'existe plus : il a été généré à nouveau ou supprimé" + AjustementsPlanning.RECHARGE));
        perimetre.filiere(utilisateurId, planning.getFiliere().getId());
        return planning;
    }

    private EnvoiConvocations envoiActuel(Planning planning) {
        return planning.estPublie()
                ? envois.findByPlanningIdAndPublicationDu(planning.getId(), planning.getPublieLe()).orElse(null)
                : null;
    }

    private EtatConvocations etat(Planning planning, EnvoiConvocations envoi) {
        List<Destinataire> destinataires = DestinatairesConvocations.de(planning);
        int[] parType = new int[TypeConvocation.values().length];
        List<String> desactives = new ArrayList<>();
        for (Destinataire d : destinataires) {
            if (d.personne().isActif()) {
                parType[d.type().ordinal()]++;
            } else {
                desactives.add(PlanningDtos.nom(d.personne()));
            }
        }
        Apercu apercu = new Apercu(parType[TypeConvocation.JURE.ordinal()],
                parType[TypeConvocation.ETUDIANT.ordinal()], parType[TypeConvocation.EXTERNE.ordinal()],
                parType[TypeConvocation.AVIS.ordinal()], desactives);
        return new EtatConvocations(planning.getId(), planning.getVersion(), apercu,
                envoi == null ? null : vue(envoi));
    }

    private EnvoiVue vue(EnvoiConvocations envoi) {
        int[] parStatut = new int[StatutConvocation.values().length];
        List<String> nonConvoques = new ArrayList<>();
        for (Convocation c : envoi.getConvocations()) {
            parStatut[c.getStatut().ordinal()]++;
            if (c.getStatut() == StatutConvocation.NON_CONVOQUE) {
                nonConvoques.add(PlanningDtos.nom(c.getDestinataire()));
            }
        }
        boolean tourne = enCours.contient(envoi.getId());
        int aEnvoyer = parStatut[StatutConvocation.A_ENVOYER.ordinal()];
        return new EnvoiVue(PlanningDtos.nom(envoi.getEnvoyePar()), envoi.getEnvoyeLe(), tourne,
                !tourne && aEnvoyer > 0, parStatut[StatutConvocation.ACCEPTEE.ordinal()],
                parStatut[StatutConvocation.ECHEC.ordinal()], aEnvoyer,
                parStatut[StatutConvocation.NON_CONVOQUE.ordinal()], nonConvoques);
    }
}
