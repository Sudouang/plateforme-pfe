package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.Preferences;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/** Le plancher de C-07 de l'US-47 : calculé à la main sur de petits cas, jamais dépassé par le glouton. */
class PlancherEquilibreTest {

    private static final Personne A = new Personne(1, "A");
    private static final Personne B = new Personne(2, "B");
    private static final Personne C = new Personne(3, "C");
    private static final Personne EXTERNE = new Personne(99, "Externe");
    private static final Plage HUIT_HEURES = new Plage(LocalDate.of(2026, 6, 15), LocalTime.of(8, 0),
            LocalTime.of(9, 0));

    private final CompositionJury composition = new CompositionJury();

    @Test
    void unProjetEncadreDOfficeEtDeuxSiegesLibresSurTroisJuresSansChargeCoutentTrois() {
        ProblemePlanning probleme = probleme(List.of(new ProjetAPlacer(10, A, true, "Réseaux")), List.of());
        // A siège d'office (1), les deux sièges libres vont à B et à C (1 + 1).
        assertThat(PlancherEquilibre.plancher(probleme, placement(10, Map.of(RoleJury.ENCADRANT, A,
                RoleJury.PRESIDENT, B, RoleJury.RAPPORTEUR, C)))).isEqualTo(3);
    }

    @Test
    void laChargeDesAutresFilieresEnvoieLesSiegesLibresAuxMoinsCharges() {
        // B siège déjà deux fois ailleurs : les sièges libres vont à C, puis à A ou C (coût 3 l'un ou l'autre).
        Occupation ailleurs = new Occupation(HUIT_HEURES, 100, Set.of(2L));
        ProblemePlanning probleme = probleme(List.of(new ProjetAPlacer(10, A, true, "Réseaux")),
                List.of(ailleurs, ailleurs));
        assertThat(PlancherEquilibre.plancher(probleme, placement(10, Map.of(RoleJury.ENCADRANT, A,
                RoleJury.PRESIDENT, B, RoleJury.RAPPORTEUR, C)))).isEqualTo(5);
    }

    @Test
    void unEncadrantExterneLaisseTroisSiegesLibresEtNeCompteDansAucuneCharge() {
        ProblemePlanning probleme = probleme(List.of(new ProjetAPlacer(10, EXTERNE, false, "Réseaux")), List.of());
        assertThat(PlancherEquilibre.plancher(probleme, placement(10, Map.of(RoleJury.PRESIDENT, A,
                RoleJury.RAPPORTEUR, B, RoleJury.EXAMINATEUR, C)))).isEqualTo(3);
    }

    @Test
    void sansSoutenancePlaceeLePlancherEstNul() {
        ProblemePlanning probleme = probleme(List.of(new ProjetAPlacer(10, A, true, "Réseaux")), List.of());
        assertThat(PlancherEquilibre.plancher(probleme, new ResultatPlanning(List.of(), List.of(), 0))).isZero();
    }

    @Test
    void leGloutonNeDescendJamaisSousLePlancherSurLesJeuxDeLaComparaison() {
        AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
        for (long graine : ComparaisonAlgorithmesTest.GRAINES_JEU) {
            for (String taille : ComparaisonAlgorithmesTest.TAILLES) {
                verifier(glouton, JeuxPlanning.jeu(Integer.parseInt(taille), graine, false));
            }
        }
        verifier(glouton, JeuxPlanning.jeu("difficile"));
    }

    private static void verifier(AlgorithmeGlouton glouton, ProblemePlanning probleme) {
        ResultatPlanning resultat = glouton.resoudre(probleme);
        long plancher = PlancherEquilibre.plancher(probleme, resultat);
        assertThat(plancher).isPositive()
                .isLessThanOrEqualTo(ScoreSouple.calculer(probleme, resultat).equilibre());
    }

    private static ProblemePlanning probleme(List<ProjetAPlacer> projets, List<Occupation> occupations) {
        return new ProblemePlanning(projets, List.of(new CreneauPlanning(1, HUIT_HEURES)),
                List.of(new SallePlanning(100, "Salle A")), List.of(A, B, C),
                Map.of(1L, List.of(HUIT_HEURES), 2L, List.of(HUIT_HEURES), 3L, List.of(HUIT_HEURES)), occupations,
                new Preferences(Map.of(), LocalTime.NOON, LocalTime.of(13, 0)));
    }

    private static ResultatPlanning placement(long projet, Map<RoleJury, Personne> jury) {
        return new ResultatPlanning(List.of(new Placement(projet, 1, 100, new EnumMap<>(jury))), List.of(), 0);
    }
}
