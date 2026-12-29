package td.insta.pfe.soutenance;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Ce que partagent les ajustements manuels d'un planning brouillon : déplacement d'une soutenance
 * (US-44) et changement d'un membre du jury (US-76). Le serveur décide toujours, avec les données du
 * moment ; un ajustement prend le verrou des calculs le temps de sa transaction ({@link VerrouPlanning}),
 * n'est accepté que sur la version affichée du planning, l'incrémente, et ne refuse que les
 * violations de contraintes dures qu'il ferait apparaître.
 */
@Component
class AjustementsPlanning {

    static final String RECHARGE = " : la page va se recharger.";
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H 'h' mm")
            .withZone(ZoneId.of("Africa/Ndjamena"));

    private final PlanningRepository plannings;
    private final SoutenanceRepository soutenances;
    private final UtilisateurRepository utilisateurs;
    private final PerimetreFilieres perimetre;
    private final PlanningService planningService;
    private final JuresAutorisesService juresAutorises;
    private final VerificateurContraintes verificateur;
    private final SolveurTimefold timefold;
    private final VerrouPlanning verrou;
    private final EntityManager entityManager;
    private final GardeAnnee garde;
    private final TransactionTemplate transaction;

    AjustementsPlanning(PlanningRepository plannings, SoutenanceRepository soutenances,
            UtilisateurRepository utilisateurs, PerimetreFilieres perimetre, PlanningService planningService,
            JuresAutorisesService juresAutorises, VerificateurContraintes verificateur, SolveurTimefold timefold,
            VerrouPlanning verrou, EntityManager entityManager, GardeAnnee garde,
            PlatformTransactionManager transactions) {
        this.plannings = plannings;
        this.soutenances = soutenances;
        this.utilisateurs = utilisateurs;
        this.perimetre = perimetre;
        this.planningService = planningService;
        this.juresAutorises = juresAutorises;
        this.verificateur = verificateur;
        this.timefold = timefold;
        this.verrou = verrou;
        this.entityManager = entityManager;
        this.garde = garde;
        this.transaction = new TransactionTemplate(transactions);
    }

    /**
     * Le planning lu avec les données du moment, et le contrôle qui en découle.
     *
     * @param jures jurés autorisés actifs de la filière, en ce moment
     */
    record Contexte(Planning planning, Filiere filiere, AnneeUniversitaire annee, List<Creneau> creneaux,
            List<Salle> salles, List<Utilisateur> jures, ProblemePlanning probleme, ControleAjustement controle) {
    }

    Contexte contexte(Long utilisateurId, Long planningId) {
        Planning planning = plannings.findById(planningId).orElseThrow(() -> conflit(
                "Ce planning n'existe plus : il a été généré à nouveau ou supprimé" + RECHARGE));
        Filiere filiere = perimetre.filiere(utilisateurId, planning.getFiliere().getId());
        AnneeUniversitaire annee = planning.getAnnee();
        List<Creneau> creneaux = planningService.creneauxDe(filiere, annee);
        List<Salle> salles = planningService.sallesDe(planning);
        List<Utilisateur> jures = juresAutorises.juresActifs(filiere.getId(), annee.getId()).orElse(List.of());
        List<Projet> projets = Stream.concat(planning.getSoutenances().stream().map(Soutenance::getProjet),
                planning.getNonPlacees().stream().map(SoutenanceNonPlacee::getProjet)).toList();
        ProblemePlanning probleme = planningService.probleme(filiere, annee, projets, creneaux, salles, jures);
        Set<Long> siennes = perimetre.de(utilisateurId).stream().map(Filiere::getId).collect(Collectors.toSet());
        Set<Long> actives = planningService.sallesActives().stream().map(Salle::getId).collect(Collectors.toSet());
        ControleAjustement controle = new ControleAjustement(probleme, planning,
                soutenances.desAutresFilieres(annee.getId(), filiere.getId()), siennes, actives);
        return new Contexte(planning, filiere, annee, creneaux, salles, jures, probleme, controle);
    }

    /**
     * Exécute l'ajustement sous le verrou des calculs, dans sa propre transaction : le verrou n'est
     * rendu qu'une fois la transaction validée, comme pour la génération. L'attente est courte (2 s)
     * et un autre ajustement ne fait jamais annoncer un calcul en cours.
     */
    <T> T sousVerrou(Long utilisateurId, Supplier<T> ajustement) {
        if (!verrou.prendreAjustement()) {
            throw conflit(verrou.enCours().isPresent() ? planningService.messageCalculEnCours(utilisateurId)
                    : "Un autre ajustement de planning est en cours : réessayez dans un instant.");
        }
        try {
            return transaction.execute(t -> ajustement.get());
        } finally {
            verrou.rendreAjustement();
        }
    }

    /**
     * Refuse une version dépassée, un planning publié, car seul un brouillon s'ajuste (H-23), et celui
     * d'une année qui n'est pas active (US-54).
     */
    void verifierModifiable(Contexte ctx, long version) {
        Planning planning = ctx.planning();
        String code = ctx.filiere().getCode();
        if (planning.getVersion() != version) {
            throw conflit("Le planning de " + code + " a changé depuis votre affichage" + dernier(planning)
                    + RECHARGE);
        }
        if (planning.estPublie()
                || planning.getSoutenances().stream().anyMatch(s -> s.getStatut() != StatutSoutenance.BROUILLON)) {
            throw conflit("Le planning de " + code + " est publié : seul un brouillon s'ajuste.");
        }
        garde.exigerActive(ctx.annee().getId());
    }

    /**
     * Le filet du vérificateur des contraintes dures (US-41) : refuse si le résultat ajusté fait
     * apparaître une violation qui n'existait pas avant. Les messages sont comparés après
     * {@code comparable}, qui peut effacer ce qui ne compte pas pour cet ajustement.
     *
     * @param refus début du message de refus, par exemple « Déplacement refusé »
     */
    void refuserNouvellesViolations(Contexte ctx, ResultatPlanning avant, ResultatPlanning apres,
            UnaryOperator<String> comparable, String refus) {
        List<String> nouvelles = nouvelles(
                verificateur.violations(ctx.probleme(), avant).stream().map(comparable).toList(),
                verificateur.violations(ctx.probleme(), apres).stream().map(comparable).toList());
        if (!nouvelles.isEmpty()) {
            throw conflit(refus + " : " + nouvelles.getFirst());
        }
    }

    Utilisateur utilisateur(Long utilisateurId) {
        return utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** Incrémente la version tout de suite, même si les pénalités ne changent pas (US-44). */
    void nouvelleVersion(Planning planning) {
        entityManager.lock(planning, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    void ecrireEnBase() {
        entityManager.flush();
    }

    /** Recalcule les pénalités du planning ajusté et renvoie la filière telle que l'écran l'affiche. */
    PlanningFiliere terminer(Contexte ctx, ResultatPlanning apres, Long utilisateurId) {
        ScoreSouple.Penalites penalites = ScoreSouple.calculer(ctx.probleme(), apres);
        ctx.planning().noter(penalites, penalites.total(timefold.poids()));
        entityManager.flush();
        return vue(ctx, utilisateurId);
    }

    PlanningFiliere vue(Contexte ctx, Long utilisateurId) {
        return planningService.vue(ctx.filiere(), ctx.annee(), utilisateurId);
    }

    static Soutenance soutenance(Planning planning, Long soutenanceId) {
        return planning.getSoutenances().stream().filter(s -> s.getId().equals(soutenanceId)).findFirst()
                .orElseThrow(() -> conflit("Cette soutenance n'est plus dans le planning" + RECHARGE));
    }

    private static String dernier(Planning planning) {
        List<AjustementSoutenance> ajustements = planning.getAjustements();
        if (ajustements.isEmpty()) {
            return "";
        }
        AjustementSoutenance a = ajustements.getLast();
        return " (dernier ajustement par " + PlanningDtos.nom(a.getAuteur()) + " à " + heure(a.getDate())
                + ")";
    }

    /** « 16 h 21 », à l'heure de N'Djamena. */
    static String heure(Instant date) {
        return HEURE.format(date);
    }

    /** Le planning enregistré, sous la forme que lit le vérificateur des contraintes dures. */
    static ResultatPlanning resultat(Planning planning) {
        List<Placement> placements = planning.getSoutenances().stream().map(s -> {
            Map<RoleJury, Personne> jury = new EnumMap<>(RoleJury.class);
            s.getMembres().forEach(m -> jury.put(m.getRole(),
                    new Personne(m.getUtilisateur().getId(), PlanningDtos.nom(m.getUtilisateur()))));
            return new Placement(s.getProjet().getId(), s.getCreneau().getId(), s.getSalle().getId(), jury);
        }).toList();
        List<NonPlace> nonPlaces = planning.getNonPlacees().stream()
                .map(n -> new NonPlace(n.getProjet().getId())).toList();
        return new ResultatPlanning(placements, nonPlaces, planning.getDureeMs());
    }

    /**
     * Les violations qui n'existaient pas avant l'ajustement. Celles qui existaient déjà (une
     * disponibilité retirée depuis la génération, un autre membre sorti de la liste) ne bloquent pas.
     */
    static List<String> nouvelles(List<String> avant, List<String> apres) {
        Map<String, Integer> restantes = new HashMap<>();
        avant.forEach(v -> restantes.merge(v, 1, Integer::sum));
        List<String> nouvelles = new ArrayList<>();
        for (String v : apres) {
            if (restantes.getOrDefault(v, 0) > 0) {
                restantes.merge(v, -1, Integer::sum);
            } else {
                nouvelles.add(v);
            }
        }
        return nouvelles;
    }

    static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
