package td.insta.pfe.jalon;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import td.insta.pfe.livrable.LivrableDtos.LivrableVue;

/** Jalons des filières (US-26). */
public final class JalonDtos {

    private JalonDtos() {
    }

    /** Un jalon de la liste envoyée par le responsable : sans id, il est nouveau. */
    public record LigneJalon(Long id, @NotBlank @Size(max = 100) String nom, @NotNull LocalDate dateLimite) {
    }

    /** La liste complète des jalons de la filière, dans l'ordre : ce qui n'y est plus est supprimé. */
    public record DemandeJalons(@NotNull List<@NotNull @Valid LigneJalon> jalons) {
    }

    /** Un jalon ; « passe » quand sa date limite est dépassée. */
    public record JalonVue(Long id, String nom, LocalDate dateLimite, boolean passe) {
    }

    /** Jalons d'une filière, vus par son responsable ou l'administrateur. */
    public record JalonsFiliere(Long filiereId, String code, String nom, List<JalonVue> jalons, long projets,
            String modifiePar, Instant modifieLe) {
    }

    public record Jalons(String annee, LocalDate debutAnnee, LocalDate finAnnee, List<String> proposes,
            List<JalonsFiliere> filieres) {
    }

    /**
     * Un projet qui suit les jalons : celui de l'étudiant, ou ceux de l'encadrant, avec toutes les
     * versions déposées (US-27), les plus récentes d'abord pour chaque jalon. {@code reprisLe} : jour de
     * la reprise d'un projet non soutenu (US-80), sinon null ; un jalon passé avant n'est pas en retard.
     */
    public record ProjetSuivi(Long id, String titre, String etudiants, List<LivrableVue> livrables,
            LocalDate reprisLe) {
    }

    public record SuiviFiliere(String code, String nom, List<JalonVue> jalons, List<ProjetSuivi> projets) {
    }

    /** Les jalons que suit l'utilisateur : ceux de sa filière, ou des filières des projets qu'il encadre. */
    public record MesJalons(String annee, List<SuiviFiliere> filieres) {
    }
}
