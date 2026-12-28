package td.insta.pfe.soutenance;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.soutenance.AjustementsPlanning.Contexte;
import td.insta.pfe.soutenance.EvenementsConvocations.ConvocationNotifiee;
import td.insta.pfe.soutenance.ModelesConvocations.Avis;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.RetraitDtos.ApercuRetrait;
import td.insta.pfe.soutenance.RetraitDtos.AvisVue;
import td.insta.pfe.soutenance.RetraitDtos.DemandeRetrait;
import td.insta.pfe.soutenance.RetraitDtos.Retraits;
import td.insta.pfe.soutenance.RetraitDtos.RetraitVue;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-79 : retrait de la publication d'un planning, pour corriger un imprévu comme un juré malade
 * (H-28, règle provisoire). Le responsable de la filière ou l'administrateur, dans son périmètre,
 * remet le planning au brouillon tant que sa première soutenance n'a pas commencé, avec un motif
 * interne. Rien n'est perdu : soutenances, jurys et ajustements restent ; la date et l'auteur de la
 * publication retirée sont gardés dans {@link RetraitPublication}.
 *
 * <p>Chaque personne notifiée d'une convocation de cette publication, hors étudiants d'une
 * soutenance non placée, reçoit un seul avis d'annulation, par le même suivi que les convocations
 * (US-78) : lignes, notification, e-mail après la validation, reprise des échecs. L'avis s'appuie
 * sur ses propres lignes et ne relit jamais le planning.
 *
 * <p>Le retrait prend les verrous dans le même ordre que la publication : celui de la publication,
 * celui des ajustements, puis la ligne du planning en base. Il ne contrôle qu'ensuite les envois en
 * cours : un envoi de convocations validé avant lui est donc toujours vu.
 */
@Service
@Transactional
public class RetraitPublicationService {

    static final int MOTIF_MIN = 10;
    static final int MOTIF_MAX = 500;
    private static final Logger LOG = LoggerFactory.getLogger(RetraitPublicationService.class);
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);

    private final AjustementsPlanning ajustements;
    private final VerrouPublication verrou;
    private final PlanningRepository plannings;
    private final EnvoiConvocationsRepository envois;
    private final RetraitPublicationRepository retraits;
    private final EnvoisEnCours enCours;
    private final EnvoisFiliere envoisFiliere;
    private final ExpediteurConvocations expediteur;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final ApplicationEventPublisher evenements;
    private final EntityManager entityManager;
    private final Clock horloge;

    RetraitPublicationService(AjustementsPlanning ajustements, VerrouPublication verrou, PlanningRepository plannings,
            EnvoiConvocationsRepository envois, RetraitPublicationRepository retraits, EnvoisEnCours enCours,
            EnvoisFiliere envoisFiliere, ExpediteurConvocations expediteur, PerimetreFilieres perimetre,
            AnneeUniversitaireRepository annees, ApplicationEventPublisher evenements, EntityManager entityManager,
            Clock horloge) {
        this.ajustements = ajustements;
        this.verrou = verrou;
        this.plannings = plannings;
        this.envois = envois;
        this.retraits = retraits;
        this.enCours = enCours;
        this.envoisFiliere = envoisFiliere;
        this.expediteur = expediteur;
        this.perimetre = perimetre;
        this.annees = annees;
        this.evenements = evenements;
        this.entityManager = entityManager;
        this.horloge = horloge;
    }

    /** Qui serait prévenu, et pourquoi le retrait serait refusé, avec les données du moment. */
    @Transactional(readOnly = true)
    public ApercuRetrait apercu(Long utilisateurId, Long planningId) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Planning planning = ctx.planning();
        EnvoiConvocations convocation = convocation(planning);
        List<Convocation> lignes = aPrevenir(convocation);
        return new ApercuRetrait(planning.getVersion(), refus(ctx),
                (int) lignes.stream().filter(c -> c.getDestinataire().isActif()).count(),
                lignes.stream().filter(c -> !c.getDestinataire().isActif())
                        .map(c -> PlanningDtos.nom(c.getDestinataire())).toList(),
                convocation != null, premiereSoutenance(planning).orElse(null));
    }

    /**
     * Remet le planning au brouillon et prévient les personnes notifiées. Hors transaction en
     * production ({@code SUPPORTS}) : comme la publication, le retrait ouvre la sienne sous les deux
     * verrous et la valide avant de les rendre.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public PlanningFiliere retirer(Long utilisateurId, Long planningId, DemandeRetrait demande) {
        String motif = motif(demande.motif());
        return verrou.publier(() -> ajustements.sousVerrou(utilisateurId, () -> {
            Contexte ctx = ajustements.contexte(utilisateurId, planningId);
            Planning planning = ctx.planning();
            entityManager.refresh(planning, LockModeType.PESSIMISTIC_WRITE);
            if (planning.getVersion() != demande.version()) {
                throw AjustementsPlanning.conflit("Le planning de " + ctx.filiere().getCode()
                        + " a changé depuis votre affichage" + AjustementsPlanning.RECHARGE);
            }
            String refus = refus(ctx);
            if (refus != null) {
                throw AjustementsPlanning.conflit(refus);
            }
            Utilisateur auteur = ajustements.utilisateur(utilisateurId);
            retraits.save(new RetraitPublication(planning, auteur, motif, horloge.instant()));
            int prevenus = prevenir(planning, auteur);
            planning.retirerPublication();
            ajustements.nouvelleVersion(planning);
            ajustements.ecrireEnBase();
            // Le motif n'est jamais journalisé : il peut parler de la santé d'une personne.
            LOG.info("Publication du planning {} retirée : {} avis de retrait à envoyer.", planning.getId(), prevenus);
            return ajustements.vue(ctx, utilisateurId);
        }));
    }

    /** Les retraits de la filière pour l'année active, même si le planning a été généré à nouveau depuis. */
    @Transactional(readOnly = true)
    public Retraits historique(Long utilisateurId, Long filiereId) {
        return lireHistorique(perimetre.filiere(utilisateurId, filiereId));
    }

    /** L'historique, dans la transaction de l'appelant : la reprise de l'avis le renvoie aussi. */
    private Retraits lireHistorique(Filiere filiere) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElse(null);
        if (annee == null) {
            return new Retraits(filiere.getId(), List.of());
        }
        List<RetraitPublication> liste = retraits.findByFiliereIdAndAnneeIdOrderByRetireLeDesc(filiere.getId(),
                annee.getId());
        Optional<Planning> courant = plannings.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId());
        List<RetraitVue> vues = new ArrayList<>();
        for (RetraitPublication r : liste) {
            EnvoiConvocations avis = avisDe(r).orElse(null);
            vues.add(new RetraitVue(r.getId(), PlanningDtos.nom(r.getPubliePar()), r.getPublieLe(),
                    PlanningDtos.nom(r.getRetirePar()), r.getRetireLe(), r.getMotif(),
                    avis == null ? null : vue(avis, sansReprise(r, courant, liste, filiere))));
        }
        return new Retraits(filiere.getId(), vues);
    }

    /**
     * Renvoie les avis en échec ou restés à envoyer, et prévient les comptes réactivés depuis ;
     * jamais un avis déjà accepté. Refusée dès qu'une nouvelle publication existe : l'avis
     * annoncerait une annulation à une personne peut-être déjà reconvoquée.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Retraits reprendreAvis(Long utilisateurId, Long retraitId) {
        return verrou.publier(() -> ajustements.sousVerrou(utilisateurId, () -> {
            RetraitPublication retrait = retraits.findById(retraitId).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce retrait de publication n'existe pas."));
            Filiere filiere = perimetre.filiere(utilisateurId, retrait.getFiliereId());
            Optional<Planning> courant = plannings.findByFiliereIdAndAnneeId(filiere.getId(), retrait.getAnneeId());
            courant.ifPresent(p -> entityManager.refresh(p, LockModeType.PESSIMISTIC_WRITE));
            String sansReprise = sansReprise(retrait, courant, retraits.findByFiliereIdAndAnneeIdOrderByRetireLeDesc(
                    filiere.getId(), retrait.getAnneeId()), filiere);
            if (sansReprise != null) {
                throw AjustementsPlanning.conflit(sansReprise);
            }
            EnvoiConvocations avis = avisDe(retrait).orElseThrow(() -> AjustementsPlanning.conflit(
                    "Personne n'avait été notifié d'une convocation : il n'y a aucun avis de retrait à reprendre."));
            if (enCours.contient(avis.getId())) {
                throw AjustementsPlanning.conflit("L'envoi de l'avis de retrait est encore en cours : attendez qu'il "
                        + "se termine pour reprendre les messages manquants.");
            }
            List<Convocation> aReprendre = avis.getConvocations().stream()
                    .filter(c -> c.getStatut() != StatutConvocation.ACCEPTEE && c.getDestinataire().isActif()).toList();
            if (aReprendre.isEmpty()) {
                throw AjustementsPlanning.conflit("Aucun avis à reprendre : chaque avis de retrait a été accepté par le "
                        + "serveur de messagerie, ou le compte de la personne est toujours désactivé.");
            }
            aReprendre.forEach(Convocation::aEnvoyer);
            notifier(filiere, avis, aReprendre);
            expediteur.lancerApresValidation(avis.getId());
            LOG.info("Reprise de l'avis de retrait {} : {} message(s).", avis.getId(), aReprendre.size());
            return lireHistorique(filiere);
        }));
    }

    /** Pourquoi le retrait est impossible maintenant, ou {@code null}. */
    private String refus(Contexte ctx) {
        Planning planning = ctx.planning();
        String code = ctx.filiere().getCode();
        if (!planning.estPublie()) {
            return "Le planning de " + code + " n'est pas publié : il n'y a aucune publication à retirer"
                    + AjustementsPlanning.RECHARGE;
        }
        if (!ctx.annee().isActive()) {
            return "Le planning de " + code + " appartient à l'année " + ctx.annee().getLibelle()
                    + ", qui n'est plus l'année active : sa publication ne se retire plus.";
        }
        Optional<Instant> premiere = premiereSoutenance(planning);
        if (premiere.isPresent() && !horloge.instant().isBefore(premiere.get())) {
            LocalDateTime debut = LocalDateTime.ofInstant(premiere.get(), Fuseau.TCHAD);
            return "La première soutenance de " + code + " a commencé le " + JOUR.format(debut) + " à "
                    + AjustementsPlanning.heure(premiere.get()) + " : la publication ne se retire plus.";
        }
        if (envoisFiliere.enCours(ctx.filiere().getId(), ctx.annee().getId()).isPresent()) {
            return "L'envoi des convocations de " + code + " est en cours : attendez qu'il se termine pour retirer "
                    + "la publication.";
        }
        return null;
    }

    /** Crée l'avis de retrait, notifie les personnes actives et le lance après la validation. */
    private int prevenir(Planning planning, Utilisateur auteur) {
        List<Convocation> lignes = aPrevenir(convocation(planning));
        if (lignes.isEmpty()) {
            return 0;
        }
        EnvoiConvocations avis = new EnvoiConvocations(planning, auteur, NatureEnvoi.RETRAIT);
        lignes.forEach(c -> avis.ajouter(c.getDestinataire(), c.getType()));
        envois.saveAndFlush(avis);
        notifier(planning.getFiliere(), avis, avis.getConvocations());
        expediteur.lancerApresValidation(avis.getId());
        return (int) avis.getConvocations().stream().filter(c -> c.getStatut() == StatutConvocation.A_ENVOYER).count();
    }

    /** Une notification par personne active qui n'en a pas encore eu pour cet avis. */
    private void notifier(Filiere filiere, EnvoiConvocations avis, List<Convocation> lignes) {
        ModelesConvocations.Contexte ctx = expediteur.contexte(filiere, avis.getPublicationDu());
        for (Convocation c : lignes) {
            if (c.getNotifieLe() == null && c.getDestinataire().isActif()) {
                Avis texte = ModelesConvocations.avisRetrait(c.getType(), ctx);
                evenements.publishEvent(new ConvocationNotifiee(c.getDestinataire().getEmail(), texte.titre(),
                        texte.message()));
                c.notifiee();
            }
        }
    }

    /** L'envoi des convocations de la publication en cours, s'il a eu lieu. */
    private EnvoiConvocations convocation(Planning planning) {
        return planning.estPublie() ? envois.findByPlanningIdAndPublicationDuAndNature(planning.getId(),
                planning.getPublieLe(), NatureEnvoi.CONVOCATION).orElse(null) : null;
    }

    /** Les personnes notifiées d'une convocation, hors avis aux étudiants d'une soutenance non placée. */
    private static List<Convocation> aPrevenir(EnvoiConvocations convocation) {
        return convocation == null ? List.of() : convocation.getConvocations().stream()
                .filter(c -> c.getNotifieLe() != null && c.getType() != TypeConvocation.AVIS).toList();
    }

    private Optional<EnvoiConvocations> avisDe(RetraitPublication r) {
        return envois.findByFiliereIdAndAnneeIdAndPublicationDuAndNature(r.getFiliereId(), r.getAnneeId(),
                r.getPublieLe(), NatureEnvoi.RETRAIT);
    }

    /** Une publication plus récente que celle retirée : le planning publié en ce moment, ou un retrait plus récent. */
    private static String sansReprise(RetraitPublication r, Optional<Planning> courant, List<RetraitPublication> tous,
            Filiere filiere) {
        boolean nouvelle = courant.filter(Planning::estPublie).isPresent()
                || tous.stream().anyMatch(autre -> autre.getPublieLe().isAfter(r.getPublieLe()));
        return nouvelle ? "Le planning de " + filiere.getCode() + " a été publié à nouveau depuis : l'avis de retrait "
                + "ne se reprend plus, pour ne pas annoncer une annulation à une personne peut-être déjà reconvoquée."
                : null;
    }

    private AvisVue vue(EnvoiConvocations avis, String sansReprise) {
        int acceptees = 0;
        int echecs = 0;
        int aEnvoyer = 0;
        List<String> nonPrevenus = new ArrayList<>();
        boolean aReprendre = false;
        for (Convocation c : avis.getConvocations()) {
            switch (c.getStatut()) {
                case ACCEPTEE -> acceptees++;
                case ECHEC -> echecs++;
                case A_ENVOYER -> aEnvoyer++;
                case NON_CONVOQUE -> nonPrevenus.add(PlanningDtos.nom(c.getDestinataire()));
            }
            aReprendre |= c.getStatut() != StatutConvocation.ACCEPTEE && c.getDestinataire().isActif();
        }
        boolean tourne = enCours.contient(avis.getId());
        return new AvisVue(tourne, !tourne && aEnvoyer > 0, acceptees, echecs, aEnvoyer, nonPrevenus.size(),
                nonPrevenus, !tourne && aReprendre && sansReprise == null, sansReprise);
    }

    /** Début de la première soutenance placée, à l'heure de N'Djamena. */
    static Optional<Instant> premiereSoutenance(Planning planning) {
        return planning.getSoutenances().stream()
                .map(s -> LocalDateTime.of(s.getCreneau().getDate(), s.getCreneau().getHeureDebut())
                        .atZone(Fuseau.TCHAD).toInstant())
                .min(Comparator.naturalOrder());
    }

    private static String motif(String motif) {
        String texte = motif == null ? "" : motif.strip();
        if (texte.length() < MOTIF_MIN || texte.length() > MOTIF_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif du retrait doit compter de "
                    + MOTIF_MIN + " à " + MOTIF_MAX + " caractères (il en compte " + texte.length() + ").");
        }
        return texte;
    }
}
