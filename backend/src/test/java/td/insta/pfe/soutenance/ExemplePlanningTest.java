package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.Preferences;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.soutenance.ScoreSouple.Penalites;

/**
 * US-42 : l'exemple du mémoire, avec 3 soutenances, une salle et trois créneaux d'une heure. Le
 * glouton choisit ses jurés par charge puis par ordre alphabétique, sans regarder les spécialités ;
 * Timefold améliore la composition des jurys. Les chiffres du mémoire sont ceux de ce test.
 */
class ExemplePlanningTest {

    static final LocalDate LUNDI = LocalDate.of(2026, 6, 15);
    static final Personne ALI = new Personne(1, "Ali");
    static final Personne BACHIR = new Personne(2, "Bachir");
    static final Personne CHANTAL = new Personne(3, "Chantal");
    static final Personne DJIBRINE = new Personne(4, "Djibrine");

    private final CompositionJury composition = new CompositionJury();
    private final AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
    private final VerificateurContraintes verificateur = new VerificateurContraintes(composition);
    private final SolveurTimefold timefold = new SolveurTimefold(glouton, verificateur, 1, 2, 4, 1, 25, 10, 42);

    static ProblemePlanning exemple() {
        List<CreneauPlanning> creneaux = List.of(creneau(10, 8), creneau(11, 9), creneau(12, 10));
        Plage matinee = new Plage(LUNDI, LocalTime.of(8, 0), LocalTime.of(11, 0));
        List<Personne> jures = List.of(ALI, BACHIR, CHANTAL, DJIBRINE);
        Map<Long, List<Plage>> dispos = jures.stream().collect(Collectors.toMap(Personne::id, p -> List.of(matinee)));
        Set<String> reseaux = Set.of(Textes.normaliser("Réseaux"));
        Set<String> logiciel = Set.of(Textes.normaliser("Génie logiciel"));
        Preferences preferences = new Preferences(
                Map.of(ALI.id(), reseaux, BACHIR.id(), logiciel, CHANTAL.id(), reseaux, DJIBRINE.id(), logiciel),
                null, null);
        List<ProjetAPlacer> projets = List.of(new ProjetAPlacer(1, ALI, true, "Réseaux"),
                new ProjetAPlacer(2, ALI, true, "Génie logiciel"), new ProjetAPlacer(3, BACHIR, true, "Réseaux"));
        return new ProblemePlanning(projets, creneaux, List.of(new SallePlanning(100, "Salle A")), jures, dispos,
                List.of(), preferences);
    }

    private static CreneauPlanning creneau(long id, int heure) {
        return new CreneauPlanning(id, new Plage(LUNDI, LocalTime.of(heure, 0), LocalTime.of(heure + 1, 0)));
    }

    /** Une ligne par soutenance : heure, projet, président, rapporteur. */
    static List<String> lignes(ResultatPlanning resultat) {
        Map<Long, Integer> heures = Map.of(10L, 8, 11L, 9, 12L, 10);
        return resultat.placements().stream().sorted((a, b) -> Long.compare(a.creneauId(), b.creneauId()))
                .map(p -> heures.get(p.creneauId()) + " h, P" + p.projetId() + " : "
                        + p.jury().get(RoleJury.PRESIDENT).nom() + " / " + p.jury().get(RoleJury.RAPPORTEUR).nom())
                .toList();
    }

    @Test
    void leGloutonDonneLeResultatDecritDansLeMemoire() {
        ProblemePlanning probleme = exemple();

        ResultatPlanning r = glouton.resoudre(probleme);

        assertThat(lignes(r)).containsExactly("8 h, P1 : Chantal / Djibrine", "9 h, P2 : Bachir / Chantal",
                "10 h, P3 : Djibrine / Ali");
        assertThat(ScoreSouple.calculer(probleme, r)).isEqualTo(new Penalites(21, 1, 3, 0));
        assertThat(ScoreSouple.calculer(probleme, r).total(ScoreSouple.Poids.DEFAUT)).isEqualTo(35);
    }

    @Test
    void timefoldAmelioreLesJurysSansRienCasser() {
        ProblemePlanning probleme = exemple();

        ResultatPlanning r = timefold.resoudre(probleme, new TerminationConfig().withMoveCountLimit(20_000L));
        BilanPlanning bilan = BilanPlanning.de(probleme, r, verificateur, ScoreSouple.Poids.DEFAUT);

        assertThat(bilan.violations()).isZero();
        assertThat(bilan.placees()).isEqualTo(3);
        assertThat(lignes(r)).containsExactly("8 h, P3 : Chantal / Ali", "9 h, P1 : Chantal / Djibrine",
                "10 h, P2 : Bachir / Djibrine");
        assertThat(bilan.penalites()).isEqualTo(new Penalites(21, 1, 1, 0));
        assertThat(bilan.total()).isEqualTo(27);
        assertThat(r.placements()).extracting(Placement::projetId).containsExactlyInAnyOrder(1L, 2L, 3L);
    }
}
