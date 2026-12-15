package td.insta.pfe.annee;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Objets échangés pour les années universitaires (US-13). */
public final class AnneeDtos {

    private AnneeDtos() {
    }

    public record DemandeAnnee(
            @NotBlank @Size(max = 9) String libelle,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin) {
    }

    public record AnneeVue(Long id, String libelle, LocalDate dateDebut, LocalDate dateFin, boolean active) {

        static AnneeVue de(AnneeUniversitaire a) {
            return new AnneeVue(a.getId(), a.getLibelle(), a.getDateDebut(), a.getDateFin(), a.isActive());
        }
    }
}
