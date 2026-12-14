package td.insta.pfe.structure;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import td.insta.pfe.utilisateur.Utilisateur;

/** Objets échangés avec le frontend pour les départements et les filières (US-10). */
public final class StructureDtos {

    private static final String FORMAT_CODE = "^\\s*[A-Za-z0-9-]{1,20}\\s*$";
    private static final String MESSAGE_CODE = "lettres, chiffres ou tirets, 20 caractères au plus";

    private StructureDtos() {
    }

    public record DemandeDepartement(
            @NotBlank @Pattern(regexp = FORMAT_CODE, message = MESSAGE_CODE) String code,
            @NotBlank @Size(max = 150) String nom) {
    }

    public record DemandeFiliere(
            @NotBlank @Pattern(regexp = FORMAT_CODE, message = MESSAGE_CODE) String code,
            @NotBlank @Size(max = 150) String nom,
            @NotNull Niveau niveau,
            @NotNull Long departementId,
            Long responsableId) {
    }

    public record DemandeActivation(boolean actif) {
    }

    public record DepartementVue(Long id, String code, String nom, boolean actif, long nombreFilieres) {
        static DepartementVue de(Departement d, long nombreFilieres) {
            return new DepartementVue(d.getId(), d.getCode(), d.getNom(), d.isActif(), nombreFilieres);
        }
    }

    public record PersonneVue(Long id, String nom, String prenom, String email) {
        static PersonneVue de(Utilisateur u) {
            return u == null ? null : new PersonneVue(u.getId(), u.getNom(), u.getPrenom(), u.getEmail());
        }
    }

    public record FiliereVue(Long id, String code, String nom, Niveau niveau, Long departementId,
            String departementNom, PersonneVue responsable, boolean actif) {
        static FiliereVue de(Filiere f) {
            return new FiliereVue(f.getId(), f.getCode(), f.getNom(), f.getNiveau(),
                    f.getDepartement().getId(), f.getDepartement().getNom(),
                    PersonneVue.de(f.getResponsable()), f.isActif());
        }
    }
}
