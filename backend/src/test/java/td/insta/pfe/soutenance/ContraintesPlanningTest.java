package td.insta.pfe.soutenance;

import static td.insta.pfe.soutenance.ExemplePlanningTest.ALI;
import static td.insta.pfe.soutenance.ExemplePlanningTest.BACHIR;
import static td.insta.pfe.soutenance.ExemplePlanningTest.CHANTAL;
import static td.insta.pfe.soutenance.ExemplePlanningTest.DJIBRINE;
import static td.insta.pfe.soutenance.ExemplePlanningTest.LUNDI;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ai.timefold.solver.core.api.score.stream.test.ConstraintVerifier;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * US-42 : chaque contrainte de Timefold, vérifiée à part sur l'exemple des trois soutenances
 * (créneaux 10, 11 et 12 de 8 h à 11 h, salle 100).
 */
class ContraintesPlanningTest {

    private static final Personne EXTERNE = new Personne(9, "Encadrant externe");

    private final ConstraintVerifier<ContraintesPlanning, PlanningSolveur> verificateur = ConstraintVerifier
            .build(new ContraintesPlanning(), PlanningSolveur.class, SoutenanceSolveur.class);
    private final CompositionJury composition = new CompositionJury();
    private final SolveurTimefold timefold = new SolveurTimefold(new AlgorithmeGlouton(composition),
            new VerificateurContraintes(composition), 1, 2, 4, 1, 25, 10, 42);

    private static Placement place(long projet, long creneau, Personne president, Personne rapporteur,
            Personne examinateur) {
        Map<RoleJury, Personne> jury = new EnumMap<>(RoleJury.class);
        jury.put(RoleJury.PRESIDENT, president);
        jury.put(RoleJury.RAPPORTEUR, rapporteur);
        if (examinateur != null) {
            jury.put(RoleJury.EXAMINATEUR, examinateur);
        }
        return new Placement(projet, creneau, 100, jury);
    }

    private PlanningSolveur modele(ProblemePlanning probleme, Placement... placements) {
        List<Placement> liste = List.of(placements);
        List<NonPlace> nonPlaces = probleme.projets().stream()
                .filter(p -> liste.stream().noneMatch(pl -> pl.projetId() == p.id()))
                .map(p -> new NonPlace(p.id(), "Non placée")).toList();
        return timefold.modele(probleme, new ResultatPlanning(liste, nonPlaces, 0));
    }

    private static ProblemePlanning avec(ProblemePlanning p, List<ProjetAPlacer> projets,
            Map<Long, List<Plage>> dispos, List<Occupation> occupations) {
        return new ProblemePlanning(projets, p.creneaux(), p.salles(), p.jures(), dispos, occupations,
                p.preferences());
    }

    @Test
    void c01UnEncadrantExterneSansExaminateur() {
        ProblemePlanning e = ExemplePlanningTest.exemple();
        ProblemePlanning p = avec(e, List.of(new ProjetAPlacer(1, EXTERNE, false, "Réseaux")), e.disponibilites(),
                List.of());

        verificateur.verifyThat(ContraintesPlanning::examinateurManquant)
                .givenSolution(modele(p, place(1, 10, CHANTAL, DJIBRINE, null))).penalizesBy(1);
        verificateur.verifyThat(ContraintesPlanning::examinateurManquant)
                .givenSolution(modele(p, place(1, 10, CHANTAL, DJIBRINE, BACHIR))).penalizesBy(0);
    }

    @Test
    void c02LEncadrantNePeutPasEtreAussiPresident() {
        verificateur.verifyThat(ContraintesPlanning::membreEnDouble)
                .givenSolution(modele(ExemplePlanningTest.exemple(), place(1, 10, ALI, DJIBRINE, null)))
                .penalizesBy(1);
    }

    @Test
    void c03UnMembreDansDeuxSoutenancesALaMemeHeure() {
        verificateur.verifyThat(ContraintesPlanning::membreEnDeuxEndroits)
                .givenSolution(modele(ExemplePlanningTest.exemple(), place(1, 10, CHANTAL, DJIBRINE, null),
                        place(3, 10, CHANTAL, ALI, null)))
                .penalizesBy(2);
        verificateur.verifyThat(ContraintesPlanning::salleEnDouble)
                .givenSolution(modele(ExemplePlanningTest.exemple(), place(1, 10, CHANTAL, DJIBRINE, null),
                        place(3, 10, CHANTAL, ALI, null)))
                .penalizesBy(1);
    }

    @Test
    void c03EtC04UnJureEtUneSalleDejaPrisDansUneAutreFiliere() {
        ProblemePlanning e = ExemplePlanningTest.exemple();
        Plage huit = new Plage(LUNDI, LocalTime.of(8, 0), LocalTime.of(9, 0));
        ProblemePlanning p = avec(e, e.projets(), e.disponibilites(),
                List.of(new Occupation(huit, 100, Set.of(CHANTAL.id()))));
        PlanningSolveur solution = modele(p, place(1, 10, CHANTAL, DJIBRINE, null));

        verificateur.verifyThat(ContraintesPlanning::membrePrisAilleurs).givenSolution(solution).penalizesBy(1);
        verificateur.verifyThat(ContraintesPlanning::sallePriseAilleurs).givenSolution(solution).penalizesBy(1);
    }

    @Test
    void c05UnMembreIndisponible() {
        ProblemePlanning e = ExemplePlanningTest.exemple();
        Map<Long, List<Plage>> dispos = new HashMap<>(e.disponibilites());
        dispos.put(DJIBRINE.id(), List.of(new Plage(LUNDI, LocalTime.of(9, 0), LocalTime.of(11, 0))));

        verificateur.verifyThat(ContraintesPlanning::membreIndisponible)
                .givenSolution(modele(avec(e, e.projets(), dispos, List.of()), place(1, 10, CHANTAL, DJIBRINE, null)))
                .penalizesBy(1);
    }

    @Test
    void uneSoutenanceNonPlaceeCouteAuNiveauIntermediaire() {
        verificateur.verifyThat(ContraintesPlanning::soutenanceNonPlacee)
                .givenSolution(modele(ExemplePlanningTest.exemple(), place(1, 10, CHANTAL, DJIBRINE, null)))
                .penalizesBy(2);
    }

    /** Le résultat du glouton décrit dans le mémoire : C-07 = 21, C-08 = 1, C-09 = 3, C-10 = 0. */
    @Test
    void lesContraintesSouplesDuResultatDuGlouton() {
        List<Placement> glouton = new ArrayList<>(List.of(place(1, 10, CHANTAL, DJIBRINE, null),
                place(2, 11, BACHIR, CHANTAL, null), place(3, 12, DJIBRINE, ALI, null)));
        PlanningSolveur solution = modele(ExemplePlanningTest.exemple(), glouton.toArray(Placement[]::new));

        verificateur.verifyThat(ContraintesPlanning::equilibre).givenSolution(solution).penalizesBy(21);
        verificateur.verifyThat(ContraintesPlanning::trous).givenSolution(solution).penalizesBy(2);
        verificateur.verifyThat(ContraintesPlanning::specialite).givenSolution(solution).penalizesBy(12);
        verificateur.verifyThat(ContraintesPlanning::changementsDeSalle).givenSolution(solution).penalizesBy(0);
    }
}
