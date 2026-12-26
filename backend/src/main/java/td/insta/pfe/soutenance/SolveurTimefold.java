package td.insta.pfe.soutenance;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import ai.timefold.solver.core.api.score.HardMediumSoftScore;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.api.solver.SolverConfigOverride;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.soutenance.ScoreSouple.Engagement;
import td.insta.pfe.soutenance.ScoreSouple.Journee;
import td.insta.pfe.soutenance.ScoreSouple.Poids;

/**
 * Planning optimisé par Timefold (US-42, cahier des charges 6.4). Le solveur part du résultat du
 * glouton : comme il garde toujours sa meilleure solution, il ne place jamais moins de soutenances que
 * lui. Il s'arrête au bout de 25 s, ou après 10 s sans amélioration, pour que lecture, calcul et
 * enregistrement tiennent sous les 30 s du cahier des charges. La graine est fixe : à arrêt égal en
 * nombre d'étapes, le résultat est le même à chaque fois.
 *
 * <p>Filet de sécurité : le résultat est contrôlé par {@link VerificateurContraintes}. S'il viole
 * une contrainte dure, ou s'il est moins bon que celui du glouton ({@link BilanPlanning}), c'est le
 * résultat du glouton qui est retenu.
 */
@Component
public class SolveurTimefold implements StrategiePlanification {

    private static final Logger JOURNAL = LoggerFactory.getLogger(SolveurTimefold.class);
    static final String MOTIF_ECARTEE = "Aucune combinaison de créneau, de salle et de jury disponibles "
            + "n'a été trouvée sans retirer une autre soutenance.";

    private final AlgorithmeGlouton glouton;
    private final VerificateurContraintes verificateur;
    private final Poids poids;
    private final Duration limite;
    private final Duration sansAmelioration;
    private final long graine;
    /**
     * Construite une seule fois, avec un premier solveur (génération de classes, environ 1 s) : chaque
     * calcul n'en bâtit ensuite qu'un solveur, en quelques millisecondes.
     */
    private SolverFactory<PlanningSolveur> usine;

    public SolveurTimefold(AlgorithmeGlouton glouton, VerificateurContraintes verificateur,
            @Value("${app.planning.poids.equilibre:1}") int equilibre, @Value("${app.planning.poids.trous:2}") int trous,
            @Value("${app.planning.poids.specialite:4}") int specialite,
            @Value("${app.planning.poids.salles:1}") int salles,
            @Value("${app.planning.limite-secondes:25}") long limite,
            @Value("${app.planning.sans-amelioration-secondes:10}") long sansAmelioration,
            @Value("${app.planning.graine:42}") long graine) {
        this.glouton = glouton;
        this.verificateur = verificateur;
        this.poids = new Poids(equilibre, trous, specialite, salles);
        this.limite = Duration.ofSeconds(limite);
        this.sansAmelioration = Duration.ofSeconds(sansAmelioration);
        this.graine = graine;
    }

    Poids poids() {
        return poids;
    }

    /**
     * Prépare Timefold dès le démarrage, dans un fil à part pour ne pas le retarder : un premier
     * calcul à froid passe plusieurs secondes (jusqu'à 30 s mesurées dans le conteneur) à générer des
     * classes, et prendrait tout le budget de la première génération demandée.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void preparer() {
        Thread.ofVirtual().name("preparation-timefold").start(this::echauffer);
    }

    /** Un petit calcul complet : une soutenance, un créneau, une salle, trois enseignants. */
    void echauffer() {
        long debut = System.nanoTime();
        Plage plage = new Plage(LocalDate.of(2000, 1, 3), LocalTime.of(8, 0), LocalTime.of(9, 0));
        List<Personne> personnes = List.of(new Personne(1, "A"), new Personne(2, "B"), new Personne(3, "C"));
        ProblemePlanning probleme = new ProblemePlanning(
                List.of(new ProjetAPlacer(1, personnes.get(0), true, "Réseaux")),
                List.of(new ProblemePlanning.CreneauPlanning(1, plage)),
                List.of(new ProblemePlanning.SallePlanning(1, "Salle")), personnes,
                Map.of(1L, List.of(plage), 2L, List.of(plage), 3L, List.of(plage)), List.of());
        resoudre(probleme, new TerminationConfig().withMoveCountLimit(1_000L));
        JOURNAL.info("Timefold prêt en {} ms.", (System.nanoTime() - debut) / 1_000_000);
    }

    /**
     * Calcul réglé comme en production : les 25 s comptent depuis le début, glouton et préparation du
     * solveur compris ; arrêt plus tôt après 10 s sans amélioration.
     */
    @Override
    public ResultatPlanning resoudre(ProblemePlanning probleme) {
        return resoudreDepuis(probleme, System.nanoTime());
    }

    /**
     * Comme {@link #resoudre(ProblemePlanning)}, mais les 25 s comptent depuis {@code debut}
     * ({@link System#nanoTime()}) : le service y inclut la lecture du problème, pour que toute la
     * génération tienne en moins de 30 s avec l'enregistrement.
     */
    public ResultatPlanning resoudreDepuis(ProblemePlanning probleme, long debut) {
        return resoudre(probleme, debut, () -> {
            long reste = limite.toMillis() - (System.nanoTime() - debut) / 1_000_000;
            return new TerminationConfig().withMillisecondsSpentLimit(Math.max(0, reste))
                    .withUnimprovedSpentLimit(sansAmelioration);
        });
    }

    /** Avec un autre arrêt : un nombre de mouvements fixe dans les tests, pour un résultat reproductible. */
    ResultatPlanning resoudre(ProblemePlanning probleme, TerminationConfig arretDuCalcul) {
        return resoudre(probleme, System.nanoTime(), () -> arretDuCalcul);
    }

    private ResultatPlanning resoudre(ProblemePlanning probleme, long debut, Supplier<TerminationConfig> arret) {
        ResultatPlanning depart = glouton.resoudre(probleme);
        if (probleme.jures().size() < 2 || probleme.salles().isEmpty() || probleme.creneaux().isEmpty()) {
            return depart;
        }
        Modele modele = new Modele(probleme, depart);
        SolverFactory<PlanningSolveur> fabrique = usine();
        // Le temps restant est calculé au dernier moment : le solveur compte le sien depuis solve().
        PlanningSolveur meilleur = fabrique
                .buildSolver(new SolverConfigOverride().withTerminationConfig(arret.get()))
                .solve(modele.solution);
        long duree = (System.nanoTime() - debut) / 1_000_000;
        ResultatPlanning resultat = modele.resultat(meilleur, depart, duree);
        return retenir(probleme, resultat, depart, meilleur.getScore());
    }

    /** Filet de sécurité : le résultat de Timefold, sauf s'il viole une contrainte dure ou fait moins bien. */
    ResultatPlanning retenir(ProblemePlanning probleme, ResultatPlanning resultat, ResultatPlanning depart,
            HardMediumSoftScore score) {
        BilanPlanning bilan = BilanPlanning.de(probleme, resultat, verificateur, poids);
        BilanPlanning bilanDepart = BilanPlanning.de(probleme, depart, verificateur, poids);
        if (bilan.violations() > 0 || !bilan.auMoinsAussiBonQue(bilanDepart)) {
            JOURNAL.warn("Résultat de Timefold écarté ({} violation(s), score {}) : celui du glouton est retenu.",
                    bilan.violations(), score);
            return new ResultatPlanning(depart.placements(), depart.nonPlaces(), resultat.dureeMs());
        }
        return resultat;
    }

    private synchronized SolverFactory<PlanningSolveur> usine() {
        if (usine == null) {
            usine = SolverFactory.create(new SolverConfig().withSolutionClass(PlanningSolveur.class)
                    .withEntityClasses(SoutenanceSolveur.class).withConstraintProviderClass(ContraintesPlanning.class)
                    .withEnvironmentMode(EnvironmentMode.NO_ASSERT).withRandomSeed(graine));
            // Premier solveur construit et jeté ici : la génération de classes et le réseau des
            // contraintes sont prêts avant que le temps restant soit calculé.
            usine.buildSolver(new SolverConfigOverride()
                    .withTerminationConfig(new TerminationConfig().withMoveCountLimit(0L)));
        }
        return usine;
    }

    /**
     * Score que Timefold donne à un résultat, quel que soit l'algorithme qui l'a produit : sert à
     * vérifier que le solveur et {@link ScoreSouple} notent de la même façon.
     */
    HardMediumSoftScore score(ProblemePlanning probleme, ResultatPlanning resultat) {
        SolutionManager<PlanningSolveur, HardMediumSoftScore> gestionnaire = SolutionManager.create(usine());
        return gestionnaire.update(modele(probleme, resultat));
    }

    /** Le modèle de Timefold d'un résultat : sert aussi à tester chaque contrainte à part. */
    PlanningSolveur modele(ProblemePlanning probleme, ResultatPlanning resultat) {
        return new Modele(probleme, resultat).solution;
    }

    /** Passage du problème au modèle de Timefold, puis retour. */
    private final class Modele {

        private final ProblemePlanning probleme;
        private final PlanningSolveur solution;
        private final Map<Long, CreneauSolveur> creneaux = new LinkedHashMap<>();
        private final Map<Long, SalleSolveur> salles = new LinkedHashMap<>();
        private final Map<Long, JureSolveur> personnes = new LinkedHashMap<>();

        Modele(ProblemePlanning probleme, ResultatPlanning depart) {
            this.probleme = probleme;
            Journee journee = Journee.de(probleme);
            Map<Long, List<Engagement>> ailleurs = ScoreSouple.engagementsDesAutresFilieres(probleme.occupations());
            probleme.creneaux().forEach(c -> creneaux.put(c.id(), new CreneauSolveur(c.id(), c.plage())));
            probleme.salles().forEach(s -> salles.put(s.id(), new SalleSolveur(s.id(), s.nom())));
            Function<Personne, JureSolveur> jure = p -> new JureSolveur(p, probleme.preferences().specialitesDe(p.id()),
                    ailleurs.getOrDefault(p.id(), List.of()), poids, journee);
            probleme.jures().forEach(p -> personnes.put(p.id(), jure.apply(p)));
            List<JureSolveur> jures = new ArrayList<>(personnes.values());
            probleme.projets().stream().filter(ProjetAPlacer::encadrantInterne)
                    .forEach(p -> personnes.computeIfAbsent(p.encadrant().id(), id -> jure.apply(p.encadrant())));

            DonneesSolveur donnees = new DonneesSolveur(probleme, poids, jures, new ArrayList<>(creneaux.values()));
            Map<Long, Placement> places = depart.placements().stream()
                    .collect(Collectors.toMap(Placement::projetId, Function.identity()));
            List<SoutenanceSolveur> soutenances = new ArrayList<>();
            for (ProjetAPlacer projet : probleme.projets()) {
                SoutenanceSolveur s = new SoutenanceSolveur(projet,
                        projet.encadrantInterne() ? personnes.get(projet.encadrant().id()) : null, donnees);
                Placement p = places.get(projet.id());
                if (p != null) {
                    s.setCreneau(creneaux.get(p.creneauId()));
                    s.setSalle(salles.get(p.salleId()));
                    s.setPresident(personnes.get(p.jury().get(RoleJury.PRESIDENT).id()));
                    s.setRapporteur(personnes.get(p.jury().get(RoleJury.RAPPORTEUR).id()));
                    Personne examinateur = p.jury().get(RoleJury.EXAMINATEUR);
                    s.setExaminateur(examinateur == null ? null : personnes.get(examinateur.id()));
                } else {
                    // Non placée : un jury quelconque, sans effet tant qu'aucun créneau n'est choisi.
                    List<JureSolveur> autres = jures.stream().filter(j -> j != s.encadrant()).toList();
                    s.setSalle(salles.values().iterator().next());
                    s.setPresident(autres.get(0));
                    s.setRapporteur(autres.get(autres.size() > 1 ? 1 : 0));
                }
                soutenances.add(s);
            }
            this.solution = new PlanningSolveur(new ArrayList<>(creneaux.values()), new ArrayList<>(salles.values()),
                    jures, soutenances);
        }

        ResultatPlanning resultat(PlanningSolveur meilleur, ResultatPlanning depart, long duree) {
            Map<Long, String> motifs = new HashMap<>();
            depart.nonPlaces().forEach(n -> motifs.put(n.projetId(), n.motif()));
            List<Placement> placements = new ArrayList<>();
            List<NonPlace> nonPlaces = new ArrayList<>();
            for (SoutenanceSolveur s : meilleur.getSoutenances()) {
                if (!s.placee()) {
                    nonPlaces.add(new NonPlace(s.getId(), motifs.getOrDefault(s.getId(), MOTIF_ECARTEE)));
                    continue;
                }
                Map<RoleJury, Personne> jury = new LinkedHashMap<>();
                if (s.encadrant() != null) {
                    jury.put(RoleJury.ENCADRANT, s.encadrant().personne());
                }
                jury.put(RoleJury.PRESIDENT, s.getPresident().personne());
                jury.put(RoleJury.RAPPORTEUR, s.getRapporteur().personne());
                if (s.getExaminateur() != null) {
                    jury.put(RoleJury.EXAMINATEUR, s.getExaminateur().personne());
                }
                placements.add(new Placement(s.getId(), s.getCreneau().getId(), s.getSalle().getId(), jury));
            }
            return new ResultatPlanning(placements, nonPlaces, duree);
        }
    }
}
