package td.insta.pfe.compte;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** Objets échangés avec le frontend pour la gestion des comptes (US-11). */
public final class CompteDtos {

    private CompteDtos() {
    }

    /**
     * Création ou modification d'un compte. Les champs du profil dépendent du rôle :
     * matricule et filière pour un étudiant ; département (grade et capacité facultatifs)
     * pour un enseignant ou un responsable ; entreprise (fonction facultative) pour un
     * encadrant externe (US-19).
     */
    public record DemandeCompte(
            @NotBlank @Size(max = 100) String nom,
            @NotBlank @Size(max = 100) String prenom,
            @NotBlank @Email @Size(max = 255) String email,
            @NotNull Role role,
            @Size(max = 30) String matricule,
            Long filiereId,
            @Size(max = 60) String grade,
            Long departementId,
            @Min(0) @Max(30) Integer capaciteEncadrement,
            @Size(max = 150) String entreprise,
            @Size(max = 100) String fonction) {
    }

    public record DemandeActivation(boolean actif) {
    }

    public record CompteVue(Long id, String nom, String prenom, String email, Role role, boolean actif,
            Instant dateCreation, String matricule, Long filiereId, String filiereNom, String grade,
            Long departementId, String departementNom, Integer capaciteEncadrement, String entreprise,
            String fonction) {

        static CompteVue de(Utilisateur u, ProfilEtudiant etudiant, ProfilEnseignant enseignant,
                ProfilExterne externe) {
            return new CompteVue(u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(), u.isActif(),
                    u.getDateCreation(),
                    etudiant == null ? null : etudiant.getMatricule(),
                    etudiant == null ? null : etudiant.getFiliere().getId(),
                    etudiant == null ? null : etudiant.getFiliere().getNom(),
                    enseignant == null ? null : enseignant.getGrade(),
                    enseignant == null ? null : enseignant.getDepartement().getId(),
                    enseignant == null ? null : enseignant.getDepartement().getNom(),
                    enseignant == null ? null : enseignant.getCapaciteEncadrement(),
                    externe == null ? null : externe.getEntreprise(),
                    externe == null ? null : externe.getFonction());
        }
    }

    public record PageVue<T>(List<T> contenu, long total, int page, int taille) {
    }
}
