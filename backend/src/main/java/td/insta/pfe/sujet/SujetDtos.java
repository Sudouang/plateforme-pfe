package td.insta.pfe.sujet;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import td.insta.pfe.structure.Filiere;

/** Objets échangés pour les sujets (US-14). */
public final class SujetDtos {

    static final int MAX_TECHNOLOGIES = 10;

    private SujetDtos() {
    }

    public record DemandeSujet(
            @NotBlank @Size(max = 200) String titre,
            @NotBlank @Size(max = 5000) String description,
            @NotBlank @Size(max = 3000) String objectifs,
            @Size(max = 2000) String prerequis,
            @NotBlank @Size(max = 100) String domaine,
            @NotNull @Min(1) @Max(2) Integer nbEtudiants,
            @NotEmpty Set<@NotNull Long> filiereIds,
            @Size(max = MAX_TECHNOLOGIES) List<@NotBlank @Size(max = 40) String> technologies) {
    }

    public record FiliereCourte(Long id, String code, String nom) {
        static FiliereCourte de(Filiere f) {
            return new FiliereCourte(f.getId(), f.getCode(), f.getNom());
        }
    }

    /** Ligne de la liste « Mes sujets ». */
    public record SujetResume(Long id, String titre, String domaine, int nbEtudiants, StatutSujet statut,
            String annee, List<FiliereCourte> filieres, Instant dateModification) {
        static SujetResume de(Sujet s) {
            return new SujetResume(s.getId(), s.getTitre(), s.getDomaine(), s.getNbEtudiants(), s.getStatut(),
                    s.getAnnee().getLibelle(), filieresDe(s), s.getDateModification());
        }
    }

    public record AuteurVue(Long id, String nom, String prenom) {
    }

    public record SujetVue(Long id, String titre, String description, String objectifs, String prerequis,
            String domaine, int nbEtudiants, List<String> technologies, List<FiliereCourte> filieres,
            StatutSujet statut, String motifRefus, boolean modifiable, String annee, AuteurVue auteur,
            Instant dateCreation, Instant dateModification) {
        static SujetVue de(Sujet s) {
            return new SujetVue(s.getId(), s.getTitre(), s.getDescription(), s.getObjectifs(), s.getPrerequis(),
                    s.getDomaine(), s.getNbEtudiants(), s.getTechnologies(), filieresDe(s), s.getStatut(),
                    s.getMotifRefus(), s.isModifiable(), s.getAnnee().getLibelle(),
                    new AuteurVue(s.getAuteur().getId(), s.getAuteur().getNom(), s.getAuteur().getPrenom()),
                    s.getDateCreation(), s.getDateModification());
        }
    }

    private static List<FiliereCourte> filieresDe(Sujet s) {
        return s.getFilieres().stream()
                .sorted(Comparator.comparing(Filiere::getCode))
                .map(FiliereCourte::de)
                .toList();
    }
}
