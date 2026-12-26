package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ai.timefold.solver.core.api.score.HardMediumSoftScore;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;

/**
 * US-42 dans la CI : Timefold, arrêté après un nombre fixe de mouvements (résultat identique sur
 * toutes les machines), comparé au glouton selon {@link BilanPlanning#DU_MEILLEUR} : 0 violation,
 * puis soutenances placées, puis pénalité souple. Les mesures de 25 s sont dans
 * {@link MesuresPlanningTest}, lancées en local.
 */
class SolveurTimefoldTest {

    private static final TerminationConfig COURT = new TerminationConfig().withMoveCountLimit(20_000L);

    private final CompositionJury composition = new CompositionJury();
    private final AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
    private final VerificateurContraintes verificateur = new VerificateurContraintes(composition);
    private final SolveurTimefold timefold = new SolveurTimefold(glouton, verificateur, 1, 2, 4, 1, 25, 10, 42);

    private BilanPlanning bilan(ProblemePlanning probleme, ResultatPlanning r) {
        return BilanPlanning.de(probleme, r, verificateur, timefold.poids());
    }

    @ParameterizedTest
    @ValueSource(strings = { "20", "50", "100", "difficile" })
    void timefoldFaitAuMoinsAussiBienQueLeGlouton(String jeu) {
        ProblemePlanning probleme = JeuxPlanning.jeu(jeu);

        BilanPlanning g = bilan(probleme, glouton.resoudre(probleme));
        BilanPlanning t = bilan(probleme, timefold.resoudre(probleme, COURT));

        assertThat(t.violations()).isZero();
        assertThat(t.placees()).isGreaterThanOrEqualTo(g.placees());
        assertThat(t.auMoinsAussiBonQue(g)).isTrue();
    }

    @Test
    void leJeuDifficileEstVraimentDifficilePourLeGlouton() {
        ProblemePlanning probleme = JeuxPlanning.jeu("difficile");

        assertThat(glouton.resoudre(probleme).placements()).hasSizeLessThan(JeuxPlanning.TAILLE_DIFFICILE);
    }

    /** Le solveur et ScoreSouple notent un même résultat de la même façon, quel que soit l'algorithme. */
    @ParameterizedTest
    @ValueSource(strings = { "20", "difficile" })
    void timefoldEtScoreSoupleDonnentLeMemeScore(String jeu) {
        ProblemePlanning probleme = JeuxPlanning.jeu(jeu);
        for (ResultatPlanning r : List.of(glouton.resoudre(probleme), timefold.resoudre(probleme, COURT))) {
            HardMediumSoftScore score = timefold.score(probleme, r);

            assertThat(score.hardScore()).isZero();
            assertThat(score.mediumScore()).isEqualTo(-r.nonPlaces().size());
            assertThat(score.softScore()).isEqualTo(-bilan(probleme, r).total());
        }
    }

    @Test
    void unResultatQuiVioleUneContrainteDureEstEcarte() {
        ProblemePlanning probleme = ExemplePlanningTest.exemple();
        ResultatPlanning depart = glouton.resoudre(probleme);
        ResultatPlanning faux = new ResultatPlanning(List.of(depart.placements().get(0),
                depart.placements().get(0)), List.of(), 7);

        ResultatPlanning retenu = timefold.retenir(probleme, faux, depart, HardMediumSoftScore.ZERO);

        assertThat(retenu.placements()).isEqualTo(depart.placements());
        assertThat(retenu.dureeMs()).isEqualTo(7);
    }

    @Test
    void unResultatQuiPlaceMoinsDeSoutenancesEstEcarte() {
        ProblemePlanning probleme = ExemplePlanningTest.exemple();
        ResultatPlanning depart = glouton.resoudre(probleme);
        ResultatPlanning moins = new ResultatPlanning(depart.placements().subList(0, 2),
                List.of(new NonPlace(3, SolveurTimefold.MOTIF_ECARTEE)), 7);

        assertThat(timefold.retenir(probleme, moins, depart, HardMediumSoftScore.ZERO).placements())
                .hasSize(3);
    }

    @Test
    void sansAssezDeJuresLeResultatDuGloutonSuffit() {
        ProblemePlanning exemple = ExemplePlanningTest.exemple();
        ProblemePlanning probleme = new ProblemePlanning(exemple.projets(), exemple.creneaux(), exemple.salles(),
                List.of(ExemplePlanningTest.ALI), exemple.disponibilites(), List.of(), exemple.preferences());

        ResultatPlanning r = timefold.resoudre(probleme);

        assertThat(r.placements()).isEmpty();
        assertThat(r.nonPlaces()).hasSize(3);
    }

    /** Le réglage de production : arrêt sur le temps, et jamais plus de 25 s en tout. */
    @Test
    void leReglageDeProductionTientDansLeTemps() {
        SolveurTimefold rapide = new SolveurTimefold(glouton, verificateur, 1, 2, 4, 1, 3, 1, 42);
        ProblemePlanning probleme = ExemplePlanningTest.exemple();

        ResultatPlanning r = rapide.resoudre(probleme);

        assertThat(r.placements()).hasSize(3);
        assertThat(r.dureeMs()).isLessThan(5_000);
    }
}
