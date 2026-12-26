package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ai.timefold.solver.core.api.score.HardMediumSoftScore;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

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

    /**
     * US-75 : un encadrant interne absent de la liste des jurés autorisés siège dans le jury de son
     * projet, mais n'est jamais président, rapporteur ni examinateur d'un autre jury.
     */
    @Test
    void unEncadrantHorsListeNeSiegeQueDansLeJuryDeSonProjet() {
        ProblemePlanning probleme = JeuxPlanning.jeu("hors-liste");
        assertThat(probleme.projets()).anyMatch(p -> JeuxPlanning.HORS_LISTE.contains(p.encadrant().id()));

        for (ResultatPlanning r : List.of(glouton.resoudre(probleme), timefold.resoudre(probleme, COURT))) {
            assertThat(verificateur.violations(probleme, r)).isEmpty();
            assertThat(r.placements()).anyMatch(p -> JeuxPlanning.HORS_LISTE.contains(
                    p.jury().get(RoleJury.ENCADRANT) == null ? -1L : p.jury().get(RoleJury.ENCADRANT).id()));
            assertThat(r.placements()).flatExtracting(p -> p.jury().entrySet().stream()
                    .filter(e -> e.getKey() != RoleJury.ENCADRANT).map(e -> e.getValue().id()).toList())
                    .doesNotContainAnyElementsOf(JeuxPlanning.HORS_LISTE);
        }
    }

    @Test
    void leJeuDifficileEstVraimentDifficilePourLeGlouton() {
        ProblemePlanning probleme = JeuxPlanning.jeu("difficile");

        assertThat(glouton.resoudre(probleme).placements()).hasSizeLessThan(JeuxPlanning.TAILLE_DIFFICILE);
    }

    /**
     * Le solveur et ScoreSouple notent un même résultat de la même façon, quel que soit l'algorithme ;
     * y compris quand des encadrants internes ne sont pas jurés autorisés (US-75).
     */
    @ParameterizedTest
    @ValueSource(strings = { "20", "difficile", "hors-liste" })
    void timefoldEtScoreSoupleDonnentLeMemeScore(String jeu) {
        ProblemePlanning probleme = JeuxPlanning.jeu(jeu);
        for (ResultatPlanning r : List.of(glouton.resoudre(probleme), timefold.resoudre(probleme, COURT))) {
            HardMediumSoftScore score = timefold.score(probleme, r);

            assertThat(score.hardScore()).isZero();
            assertThat(score.mediumScore()).isEqualTo(-r.nonPlaces().size());
            assertThat(score.softScore()).isEqualTo(-bilan(probleme, r).total());
        }
    }

    /**
     * Cas construit exprès pour montrer une limite du glouton, pas un cas réel. Une seule salle, trois
     * créneaux (8 h, 9 h, 10 h) ; P1 (encadrant Ali) et P2 (encadrant Bachir) ont chacun deux créneaux
     * où leur encadrant est libre. Le glouton place d'abord P1 à 8 h ; P2 n'a plus que 9 h, où aucun
     * autre enseignant n'est libre. Timefold déplace P1 à 10 h et place P2 à 8 h.
     */
    @Test
    void casConstruitOuTimefoldPlaceUneSoutenanceQueLeGloutonLaisse() {
        ProblemePlanning e = ExemplePlanningTest.exemple();
        Plage huit = e.creneaux().get(0).plage();
        Plage neuf = e.creneaux().get(1).plage();
        Plage dix = e.creneaux().get(2).plage();
        ProblemePlanning probleme = new ProblemePlanning(
                List.of(new ProjetAPlacer(1, ExemplePlanningTest.ALI, true, null),
                        new ProjetAPlacer(2, ExemplePlanningTest.BACHIR, true, null)),
                e.creneaux(), e.salles(), e.jures(),
                Map.of(1L, List.of(huit, dix), 2L, List.of(huit, neuf), 3L, List.of(huit, dix), 4L, List.of(huit, dix)),
                List.of(), e.preferences());

        ResultatPlanning g = glouton.resoudre(probleme);
        ResultatPlanning t = timefold.resoudre(probleme, COURT);

        assertThat(g.placements()).extracting(Placement::projetId).containsExactly(1L);
        assertThat(g.nonPlaces()).extracting(NonPlace::projetId).containsExactly(2L);
        assertThat(t.placements()).hasSize(2);
        assertThat(bilan(probleme, t).violations()).isZero();
        assertThat(t.placements()).extracting(Placement::projetId, Placement::creneauId)
                .containsExactlyInAnyOrder(tuple(1L, 12L), tuple(2L, 10L));
    }

    @Test
    void lePrechauffageFaitUnPetitCalculCompletSansErreur() {
        timefold.echauffer();

        ProblemePlanning probleme = ExemplePlanningTest.exemple();
        assertThat(timefold.resoudre(probleme, COURT).placements()).hasSize(3);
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
