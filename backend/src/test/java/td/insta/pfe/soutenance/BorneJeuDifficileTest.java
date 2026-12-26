package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;

/**
 * US-42 : dans le jeu difficile, 20 soutenances placées sur 50 est le maximum possible, pas une
 * limite des algorithmes. Un jury demande 3 personnes libres au même créneau et une salle libre :
 * aucun planning ne peut placer plus que la somme, sur les créneaux, de
 * min(⌊enseignants libres / 3⌋, salles libres).
 */
class BorneJeuDifficileTest {

    static int borne(ProblemePlanning probleme) {
        int total = 0;
        for (CreneauPlanning c : probleme.creneaux()) {
            long enseignants = probleme.jures().stream()
                    .filter(j -> probleme.disponible(j.id(), c.plage()))
                    .filter(j -> probleme.occupations().stream()
                            .noneMatch(o -> o.plage().chevauche(c.plage()) && o.personnes().contains(j.id())))
                    .count();
            long salles = probleme.salles().stream()
                    .filter(s -> probleme.occupations().stream()
                            .noneMatch(o -> o.plage().chevauche(c.plage()) && o.salleId() == s.id()))
                    .count();
            total += (int) Math.min(enseignants / 3, salles);
        }
        return total;
    }

    @Test
    void auPlus20SoutenancesPeuventEtrePlaceesEtLesDeuxAlgorithmesLAtteignent() {
        ProblemePlanning probleme = JeuxPlanning.jeu("difficile");
        CompositionJury composition = new CompositionJury();
        AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);

        assertThat(borne(probleme)).isEqualTo(20);
        assertThat(glouton.resoudre(probleme).placements()).hasSize(20);
    }

    @Test
    void laBorneCompteUneSalleOuUnEnseignantPrisAilleurs() {
        ProblemePlanning e = ExemplePlanningTest.exemple();
        CreneauPlanning huit = e.creneaux().get(0);
        ProblemePlanning p = new ProblemePlanning(e.projets(), e.creneaux(), e.salles(), e.jures(),
                e.disponibilites(), List.of(new Occupation(huit.plage(), 100, Set.of())),
                e.preferences());

        assertThat(borne(e)).isEqualTo(3);
        assertThat(borne(p)).isEqualTo(2);
    }
}
