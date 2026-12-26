package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Set;

import ai.timefold.solver.core.api.domain.common.PlanningId;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ScoreSouple.Engagement;
import td.insta.pfe.soutenance.ScoreSouple.Journee;
import td.insta.pfe.soutenance.ScoreSouple.Poids;

/**
 * Une personne qui peut siéger (US-42), avec ce qu'il faut pour les contraintes souples : ses
 * spécialités (C-09) et ses jurys déjà placés dans les autres filières (C-07, C-08, C-10).
 */
public final class JureSolveur {

    @PlanningId
    private final Long id;
    private final Personne personne;
    private final Set<String> specialites;
    private final List<Engagement> ailleurs;
    private final Poids poids;
    private final Journee journee;

    JureSolveur(Personne personne, Set<String> specialites, List<Engagement> ailleurs, Poids poids,
            Journee journee) {
        this.id = personne.id();
        this.personne = personne;
        this.specialites = specialites;
        this.ailleurs = ailleurs;
        this.poids = poids;
        this.journee = journee;
    }

    Poids poids() {
        return poids;
    }

    Journee journee() {
        return journee;
    }

    public Long getId() {
        return id;
    }

    Personne personne() {
        return personne;
    }

    Set<String> specialites() {
        return specialites;
    }

    List<Engagement> ailleurs() {
        return ailleurs;
    }

    @Override
    public String toString() {
        return personne.nom();
    }
}
