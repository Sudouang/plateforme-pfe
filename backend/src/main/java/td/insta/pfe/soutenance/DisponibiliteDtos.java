package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Objets échangés avec l'écran « Mes disponibilités » (US-40). */
public final class DisponibiliteDtos {

    /** Garde-fou : 31 jours de 48 cases tiennent largement dedans. */
    static final int CASES_MAX = 2000;

    private DisponibiliteDtos() {
    }

    /** Une case de 30 min cochée. */
    public record CaseCochee(@NotNull LocalDate date, @NotNull LocalTime debut) {
    }

    /** Toutes les cases cochées de la grille : elles remplacent la saisie précédente sur ces jours. */
    public record DemandeDisponibilites(@NotNull @Size(max = CASES_MAX) List<@Valid @NotNull CaseCochee> cases) {
    }

    /** Un jour de la grille : les débuts de ses cases de 30 min et ceux qui sont cochés. */
    public record JourGrille(LocalDate date, List<LocalTime> cases, List<LocalTime> cochees) {
    }

    /**
     * La grille de l'utilisateur.
     *
     * @param facultatif vrai pour un encadrant externe : la saisie n'est pas obligatoire (H-14)
     * @param plagesIgnorees plages déjà saisies qui ne recouvrent plus aucune case, après un changement
     *        de période : conservées, mais sans effet (H-11)
     */
    public record MesDisponibilites(String annee, boolean facultatif, int pasMinutes, List<JourGrille> jours,
            int plagesIgnorees) {
    }
}
