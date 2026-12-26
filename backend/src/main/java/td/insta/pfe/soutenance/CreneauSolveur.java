package td.insta.pfe.soutenance;

import ai.timefold.solver.core.api.domain.common.PlanningId;

/** Un créneau de la filière, valeur possible d'une soutenance (US-42). */
public final class CreneauSolveur {

    @PlanningId
    private final Long id;
    private final Plage plage;

    CreneauSolveur(long id, Plage plage) {
        this.id = id;
        this.plage = plage;
    }

    public Long getId() {
        return id;
    }

    Plage plage() {
        return plage;
    }

    @Override
    public String toString() {
        return plage.date() + " " + plage.debut();
    }
}
