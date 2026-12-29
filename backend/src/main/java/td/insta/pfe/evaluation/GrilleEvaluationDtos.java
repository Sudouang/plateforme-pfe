package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.NotNull;

/** Grilles d'évaluation des filières (US-49). */
public final class GrilleEvaluationDtos {

    private GrilleEvaluationDtos() {
    }

    /**
     * Un critère envoyé ; sans id, il est nouveau. La pondération est lue en décimal pour refuser 12,5,
     * qu'un entier tronquerait à 12 sans rien dire.
     */
    public record DemandeCritere(Long id, String libelle, BigDecimal ponderation) {
    }

    /**
     * La grille complète, dans l'ordre : un critère absent est supprimé. {@code version} est celle de la
     * grille affichée, ou null si la filière n'en avait pas : elle révèle une modification faite entre-temps.
     */
    public record DemandeGrille(Long version, @NotNull List<@NotNull DemandeCritere> criteres) {
    }

    public record CritereVue(Long id, String libelle, int ponderation) {
    }

    /**
     * La grille d'une filière ; {@code version} est null et la liste vide tant qu'elle n'en a pas.
     * {@code bloquee} : le jury a commencé à noter, elle ne se modifie plus (US-50).
     */
    public record GrilleFiliere(Long filiereId, String code, String nom, Long version, List<CritereVue> criteres,
            String modifieePar, Instant modifieeLe, boolean bloquee) {
    }

    public record Grilles(String annee, List<GrilleFiliere> filieres) {
    }
}
