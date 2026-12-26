package td.insta.pfe.soutenance;

import ai.timefold.solver.core.api.domain.common.PlanningId;

/** Une salle active, valeur possible d'une soutenance (US-42). */
public final class SalleSolveur {

    @PlanningId
    private final Long id;
    private final String nom;

    SalleSolveur(long id, String nom) {
        this.id = id;
        this.nom = nom;
    }

    public Long getId() {
        return id;
    }

    @Override
    public String toString() {
        return nom;
    }
}
