package td.insta.pfe.soutenance;

import static td.insta.pfe.soutenance.AjustementsPlanning.conflit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.AjustementsPlanning.Contexte;
import td.insta.pfe.soutenance.PlanningDtos.BlocagePublication;
import td.insta.pfe.soutenance.PlanningDtos.ControlesPublication;
import td.insta.pfe.soutenance.PlanningDtos.DemandePublication;
import td.insta.pfe.soutenance.PlanningDtos.NonPlaceeAPublier;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Publication du planning des soutenances d'une filière (US-45, BF-20, H-26) : le responsable de la
 * filière ou l'administrateur publie le brouillon. Le serveur reprend d'abord chaque
 * contrôle avec les données du moment ; une seule contrainte dure violée empêche de publier, et
 * chaque problème est donné avec sa raison et ce que l'utilisateur peut faire. Les soutenances non
 * placées n'empêchent pas la publication, mais l'utilisateur doit les avoir vues et confirmées.
 *
 * <p>La publication prend le verrou des calculs, comme un ajustement, et celui de la publication
 * ({@link VerrouPublication}) : ni un autre ajustement, ni une période, une disponibilité, une salle
 * ou le sujet d'un groupe ne peuvent changer pendant qu'elle se fait. Les convocations partent
 * ensuite par un bouton à part (US-78). Seul un retrait (US-79) remet le planning au brouillon ; pendant
 * l'envoi de son avis, la publication attend.
 */
@Service
@Transactional
public class PublicationPlanningService {

    static final String REGENERER = "Générez à nouveau le planning (bouton « Générer à nouveau ») : "
            + "cela efface les ajustements faits à la main.";
    private static final String REMPLACER = "Remplacez ce membre (bouton « Remplacer »).";

    private final AjustementsPlanning ajustements;
    private final PlanningService planningService;
    private final JuresAutorisesService juresAutorises;
    private final VerificateurContraintes verificateur;
    private final VerrouPublication verrou;
    private final EnvoisFiliere envoisFiliere;
    private final EnvoiConvocationsRepository envois;

    PublicationPlanningService(AjustementsPlanning ajustements, PlanningService planningService,
            JuresAutorisesService juresAutorises, VerificateurContraintes verificateur, VerrouPublication verrou,
            EnvoisFiliere envoisFiliere, EnvoiConvocationsRepository envois) {
        this.ajustements = ajustements;
        this.planningService = planningService;
        this.juresAutorises = juresAutorises;
        this.verificateur = verificateur;
        this.verrou = verrou;
        this.envoisFiliere = envoisFiliere;
        this.envois = envois;
    }

    /** Ce que la publication trouverait maintenant : blocages, avertissements et non placées. */
    @Transactional(readOnly = true)
    public ControlesPublication controles(Long utilisateurId, Long planningId) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        if (ctx.planning().estPublie()) {
            throw dejaPublie(ctx);
        }
        return controles(ctx, ajustements.utilisateur(utilisateurId));
    }

    /**
     * Publie le planning, s'il est toujours tel que l'utilisateur l'a vu et qu'aucune contrainte dure
     * n'est violée. Hors transaction en production ({@code SUPPORTS}) : la publication ouvre la sienne
     * sous les deux verrous et la valide avant de les rendre.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public PlanningFiliere publier(Long utilisateurId, Long planningId, DemandePublication demande) {
        return verrou.publier(() -> ajustements.sousVerrou(utilisateurId, () -> {
            Contexte ctx = ajustements.contexte(utilisateurId, planningId);
            Planning planning = ctx.planning();
            if (planning.estPublie()) {
                throw dejaPublie(ctx);
            }
            ajustements.verifierModifiable(ctx, demande.version());
            String code = ctx.filiere().getCode();
            envoisFiliere.refuserPendantAvisDeRetrait(ctx.filiere().getId(), ctx.annee().getId(), code,
                    "pour publier à nouveau");
            if (planning.getSoutenances().isEmpty()) {
                throw conflit("Le planning de " + code + " ne compte aucune soutenance placée : il n'y a rien "
                        + "à publier.");
            }
            Utilisateur auteur = ajustements.utilisateur(utilisateurId);
            ControlesPublication controles = controles(ctx, auteur);
            if (!controles.blocages().isEmpty()) {
                throw conflit(refus(controles.blocages()));
            }
            refuserNonPlaceesNonConfirmees(controles.nonPlacees(), demande.nonPlaceesConfirmees());
            planning.publier(auteur);
            ajustements.nouvelleVersion(planning);
            ajustements.ecrireEnBase();
            return ajustements.vue(ctx, utilisateurId);
        }));
    }

    private ControlesPublication controles(Contexte ctx, Utilisateur appelant) {
        Planning planning = ctx.planning();
        boolean administrateur = appelant.getRole() == Role.ADMINISTRATEUR;
        List<BlocagePublication> blocages = new ArrayList<>();
        planning.getSoutenances().stream()
                .sorted(Comparator.comparing((Soutenance s) -> s.getCreneau().getDate())
                        .thenComparing(s -> s.getCreneau().getHeureDebut()).thenComparing(s -> s.getSalle().getNom()))
                .forEach(s -> blocages.addAll(blocages(ctx, s, administrateur)));
        blocages.addAll(projetsAbsents(ctx));
        if (blocages.isEmpty()) {
            // Le filet du vérificateur (US-41) : une violation que les contrôles lisibles n'ont pas vue.
            verificateur.violations(ctx.probleme(), AjustementsPlanning.resultat(planning)).forEach(v -> blocages
                    .add(new BlocagePublication(null, null, null, null, null, "Contrainte dure non respectée : " + v,
                            REGENERER)));
        }
        List<NonPlaceeAPublier> nonPlacees = planning.getNonPlacees().stream()
                .map(n -> new NonPlaceeAPublier(n.getProjet().getId(), n.getProjet().getSujet().getTitre(),
                        n.getProjet().getEtat() == EtatProjet.ABANDONNE))
                .sorted(Comparator.comparing(NonPlaceeAPublier::sujet)).toList();
        return new ControlesPublication(planning.getVersion(), planning.getSoutenances().size(), blocages,
                avertissements(ctx, blocages), nonPlacees);
    }

    /** Les problèmes d'une soutenance placée : projet, encadrant, salle, puis chaque membre du jury. */
    private static List<BlocagePublication> blocages(Contexte ctx, Soutenance s, boolean administrateur) {
        Projet projet = s.getProjet();
        if (projet.getEtat() == EtatProjet.ABANDONNE) {
            return List.of(blocage(s, "Le projet a été abandonné depuis la génération.", REGENERER));
        }
        String encadrant = encadrantChange(s);
        if (encadrant != null) {
            return List.of(blocage(s, encadrant, REGENERER));
        }
        List<BlocagePublication> liste = new ArrayList<>();
        String salle = ctx.controle().raisonSallePubliee(s);
        if (salle != null) {
            liste.add(blocage(s, salle, remedeSalle(ctx, s, administrateur)));
        }
        s.getMembres().stream().sorted(Comparator.comparing(MembreJury::getRole)).forEach(m -> {
            String probleme = probleme(ctx, s, m);
            if (probleme != null) {
                liste.add(blocage(s, probleme, remede(ctx, m, administrateur)));
            }
        });
        return liste;
    }

    private static String remedeSalle(Contexte ctx, Soutenance s, boolean administrateur) {
        if (ctx.controle().salleActive(s.getSalle())) {
            return "Déplacez l'une des deux soutenances (bouton « Déplacer »).";
        }
        return administrateur ? "Déplacez la soutenance (bouton « Déplacer »), ou réactivez la salle sur la page "
                + "« Salles »." : "Déplacez la soutenance (bouton « Déplacer »), ou demandez à l'administrateur de "
                        + "réactiver la salle.";
    }

    private static String probleme(Contexte ctx, Soutenance s, MembreJury m) {
        Utilisateur u = m.getUtilisateur();
        if (!u.isActif()) {
            return PlanningDtos.nom(u) + " (" + ControleAjustement.libelle(m.getRole()) + ") : son compte est "
                    + "désactivé.";
        }
        return ctx.controle().raisonMembre(s, m);
    }

    private static String remede(Contexte ctx, MembreJury m, boolean administrateur) {
        Utilisateur u = m.getUtilisateur();
        if (m.getRole() == RoleJury.ENCADRANT) {
            if (!u.isActif()) {
                return administrateur ? "Réactivez son compte sur la page « Comptes »."
                        : "Demandez à l'administrateur de réactiver son compte.";
            }
            return "Déplacez la soutenance (bouton « Déplacer ») : l'encadrant siège d'office.";
        }
        if (!u.isActif() || !ctx.controle().autorise(u)) {
            return REMPLACER;
        }
        return "Déplacez la soutenance ou remplacez ce membre (boutons « Déplacer » et « Remplacer »).";
    }

    /**
     * L'encadrant du projet n'est plus celui du jury (C-01) : le sujet a changé, ou l'encadrant est
     * devenu externe ou interne ; {@code null} sinon.
     */
    private static String encadrantChange(Soutenance s) {
        Utilisateur actuel = s.getProjet().getEncadrant();
        boolean interne = actuel.getRole() != Role.ENCADRANT_EXTERNE;
        MembreJury encadrant = s.getMembres().stream().filter(m -> m.getRole() == RoleJury.ENCADRANT).findFirst()
                .orElse(null);
        boolean examinateur = s.getMembres().stream().anyMatch(m -> m.getRole() == RoleJury.EXAMINATEUR);
        if (interne && (encadrant == null || !encadrant.getUtilisateur().getId().equals(actuel.getId()))) {
            return "L'encadrant du projet a changé depuis la génération : c'est maintenant " + PlanningDtos.nom(actuel)
                    + (encadrant == null ? "." : ", et non plus " + PlanningDtos.nom(encadrant.getUtilisateur()) + ".");
        }
        if (!interne && (encadrant != null || !examinateur)) {
            return "L'encadrant du projet a changé depuis la génération : c'est maintenant " + PlanningDtos.nom(actuel)
                    + ", encadrant externe, qu'un examinateur de l'INSTA doit remplacer dans le jury.";
        }
        return null;
    }

    /** Les projets de la filière qui ne sont ni placés ni non placés : attribués après la génération. */
    private List<BlocagePublication> projetsAbsents(Contexte ctx) {
        Set<Long> presents = Stream.concat(ctx.planning().getSoutenances().stream().map(Soutenance::getProjet),
                ctx.planning().getNonPlacees().stream().map(SoutenanceNonPlacee::getProjet)).map(Projet::getId)
                .collect(Collectors.toSet());
        return planningService.projetsDe(ctx.filiere(), ctx.annee()).stream()
                .filter(p -> !presents.contains(p.getId()))
                .map(p -> new BlocagePublication(null, p.getSujet().getTitre(), null, null, null,
                        "Ce projet a été attribué après la génération : il n'est pas dans le planning.", REGENERER))
                .toList();
    }

    /**
     * US-79 : des avis de retrait d'une publication précédente en échec ou restés à envoyer. Ils ne
     * bloquent pas, mais après cette publication ils ne se reprendront plus.
     */
    private Optional<String> avisDeRetraitManquants(Contexte ctx) {
        long manquants = envois.findByFiliereIdAndAnneeIdAndNatureOrderByPublicationDuDesc(ctx.filiere().getId(),
                ctx.annee().getId(), NatureEnvoi.RETRAIT).stream().limit(1).flatMap(e -> e.getConvocations().stream())
                .filter(c -> c.getStatut() == StatutConvocation.ECHEC || c.getStatut() == StatutConvocation.A_ENVOYER)
                .count();
        if (manquants == 0) {
            return Optional.empty();
        }
        return Optional.of((manquants == 1 ? "1 avis de retrait n'a pas été accepté"
                : manquants + " avis de retrait n'ont pas été acceptés") + " par le serveur de messagerie (échec ou "
                + "envoi interrompu). Après cette publication, ils ne se reprendront plus : une personne qui ne "
                + "siège plus n'apprendrait l'annulation que par sa notification. Reprenez l'envoi de l'avis avant "
                + "de publier, ou prévenez-la autrement.");
    }

    private List<String> avertissements(Contexte ctx, List<BlocagePublication> blocages) {
        List<String> avertissements = new ArrayList<>();
        Planning planning = ctx.planning();
        boolean listeModifiee = juresAutorises.liste(ctx.filiere().getId(), ctx.annee().getId())
                .filter(l -> l.modifieeApres(planning.getDateGeneration())).isPresent();
        if (listeModifiee && blocages.isEmpty()) {
            avertissements.add("La liste des jurés autorisés de " + ctx.filiere().getCode() + " a changé depuis la "
                    + "génération, mais aucun membre d'un jury n'en est sorti.");
        }
        avisDeRetraitManquants(ctx).ifPresent(avertissements::add);
        if (!planning.getNonPlacees().isEmpty()) {
            avertissements.add("Les constats des soutenances non placées datent de la génération : « Placer à la "
                    + "main » cherche une place avec les données d'aujourd'hui.");
        }
        return avertissements;
    }

    private static BlocagePublication blocage(Soutenance s, String raison, String remede) {
        Creneau c = s.getCreneau();
        return new BlocagePublication(s.getId(), s.getProjet().getSujet().getTitre(), c.getDate(), c.getHeureDebut(),
                s.getSalle().getNom(), raison, remede);
    }

    private static String refus(List<BlocagePublication> blocages) {
        BlocagePublication premier = blocages.getFirst();
        int n = blocages.size();
        return "Publication refusée : " + (n == 1 ? "un problème reste" : n + " problèmes restent")
                + " à corriger. " + (n == 1 ? "" : "Le premier : ")
                + (premier.projet() == null ? "" : "« " + premier.projet() + " » : ") + premier.raison();
    }

    /** Le serveur exige la confirmation des non placées, même si l'écran l'a déjà demandée (H-26). */
    private static void refuserNonPlaceesNonConfirmees(List<NonPlaceeAPublier> nonPlacees, List<Long> confirmees) {
        Set<Long> attendues = nonPlacees.stream().map(NonPlaceeAPublier::projetId).collect(Collectors.toSet());
        if (attendues.isEmpty() || attendues.equals(new HashSet<>(confirmees))) {
            return;
        }
        int n = nonPlacees.size();
        String titres = nonPlacees.stream().map(p -> "« " + p.sujet() + " »").collect(Collectors.joining(", "));
        throw conflit((n == 1 ? "Une soutenance n'est pas placée : " : n + " soutenances ne sont pas placées : ")
                + titres + ". Confirmez pour publier sans " + (n == 1 ? "elle" : "elles")
                + " : " + (n == 1 ? "elle restera non planifiée." : "elles resteront non planifiées."));
    }

    private static RuntimeException dejaPublie(Contexte ctx) {
        Planning p = ctx.planning();
        return conflit("Le planning de " + ctx.filiere().getCode() + " a déjà été publié par "
                + PlanningDtos.nom(p.getPubliePar()) + " le " + Formats.date(p.getPublieLe().atZone(Fuseau.TCHAD)
                        .toLocalDate()) + " à " + AjustementsPlanning.heure(p.getPublieLe()) + AjustementsPlanning.RECHARGE);
    }
}
