package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/** US-44 : le vérificateur des contraintes dures sert de filet après le contrôle d'un déplacement. */
class DeplacementServiceTest {

    @Test
    void seulesLesViolationsApparuesAvecLeDeplacementComptent() {
        List<String> avant = List.of("C-05 : X n'est pas disponible (projet 1).", "C-04 : la salle 3 accueille deux"
                + " soutenances à la fois.");
        List<String> apres = List.of("C-04 : la salle 3 accueille deux soutenances à la fois.",
                "C-04 : la salle 3 accueille deux soutenances à la fois.", "C-05 : X n'est pas disponible (projet 1).");

        // Une violation déjà là ne bloque pas ; la même, en double, est nouvelle.
        assertThat(AjustementsPlanning.nouvelles(avant, apres))
                .containsExactly("C-04 : la salle 3 accueille deux soutenances à la fois.");
        assertThat(AjustementsPlanning.nouvelles(apres, avant)).isEmpty();
        assertThat(AjustementsPlanning.nouvelles(List.of(), List.of())).isEmpty();
    }

    @Test
    void leDeplacementNeChangeQueLaPlaceDuProjetEtGardeSonJury() {
        Map<RoleJury, Personne> jury = Map.of(RoleJury.ENCADRANT, new Personne(7, "Hawa Ahmat"));
        ResultatPlanning resultat = new ResultatPlanning(List.of(new Placement(1, 10, 20, jury),
                new Placement(2, 11, 20, Map.of())), List.of(new NonPlace(3)), 42);

        ResultatPlanning apres = DeplacementService.deplace(resultat, 1, 12, 21);

        assertThat(apres.placements()).containsExactly(new Placement(1, 12, 21, jury),
                new Placement(2, 11, 20, Map.of()));
        assertThat(apres.nonPlaces()).containsExactly(new NonPlace(3));
        assertThat(apres.dureeMs()).isEqualTo(42);
    }
}
