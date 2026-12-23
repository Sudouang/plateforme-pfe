package td.insta.pfe.soutenance;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Objets échangés avec le frontend pour les salles (US-38). */
public final class SalleDtos {

    /** Garde-fou contre une faute de frappe ; ce n'est pas une règle de l'INSTA. */
    static final int CAPACITE_MAX = 1000;

    private SalleDtos() {
    }

    public record DemandeSalle(
            @NotBlank @Size(max = 100) String nom,
            @NotNull @Positive @Max(CAPACITE_MAX) Integer capacite,
            @Size(max = 255) String equipement) {
    }

    public record DemandeActivation(boolean actif) {
    }

    public record SalleVue(Long id, String nom, int capacite, String equipement, boolean actif) {
        static SalleVue de(Salle s) {
            return new SalleVue(s.getId(), s.getNom(), s.getCapacite(), s.getEquipement(), s.isActif());
        }
    }
}
