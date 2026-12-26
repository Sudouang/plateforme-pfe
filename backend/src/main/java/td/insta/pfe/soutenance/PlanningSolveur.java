package td.insta.pfe.soutenance;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.solution.ProblemFactCollectionProperty;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.HardMediumSoftScore;

/**
 * Le planning tel que Timefold le cherche (US-42). Score à trois niveaux : dur (C-01 à C-06,
 * jamais violées dans un résultat retenu), moyen (soutenances non placées), souple (C-07 à C-10).
 */
@PlanningSolution
public class PlanningSolveur {

    @ProblemFactCollectionProperty
    @ValueRangeProvider
    private List<CreneauSolveur> creneaux;
    @ProblemFactCollectionProperty
    @ValueRangeProvider
    private List<SalleSolveur> salles;
    @ProblemFactCollectionProperty
    @ValueRangeProvider(id = "jures")
    private List<JureSolveur> jures;
    @PlanningEntityCollectionProperty
    private List<SoutenanceSolveur> soutenances;
    @PlanningScore
    private HardMediumSoftScore score;

    /** Requis par Timefold pour copier la solution. */
    public PlanningSolveur() {
    }

    PlanningSolveur(List<CreneauSolveur> creneaux, List<SalleSolveur> salles, List<JureSolveur> jures,
            List<SoutenanceSolveur> soutenances) {
        this.creneaux = creneaux;
        this.salles = salles;
        this.jures = jures;
        this.soutenances = soutenances;
    }

    public List<CreneauSolveur> getCreneaux() {
        return creneaux;
    }

    public List<SalleSolveur> getSalles() {
        return salles;
    }

    public List<JureSolveur> getJures() {
        return jures;
    }

    public List<SoutenanceSolveur> getSoutenances() {
        return soutenances;
    }

    public HardMediumSoftScore getScore() {
        return score;
    }

    public void setScore(HardMediumSoftScore score) {
        this.score = score;
    }
}
