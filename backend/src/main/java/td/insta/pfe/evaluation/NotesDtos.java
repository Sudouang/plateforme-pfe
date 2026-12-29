package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import td.insta.pfe.soutenance.RoleJury;

/** Les notes d'un membre du jury (US-50) : seulement les siennes, jamais celles des autres. */
public final class NotesDtos {

    private NotesDtos() {
    }

    /**
     * Une note à enregistrer. {@code valeur} null l'efface ; {@code precedente} est la note affichée
     * avant la saisie, null s'il n'y en avait pas : elle révèle une modification faite ailleurs.
     */
    public record DemandeNote(@NotNull Long critereId, BigDecimal valeur, BigDecimal precedente) {
    }

    /** Seulement les notes changées ; {@code versionGrille} est celle de la grille affichée. */
    public record DemandeNotes(Long versionGrille, @NotNull List<@NotNull DemandeNote> notes) {
    }

    /** Un critère et la note de la personne connectée, ou null s'il n'est pas encore noté. */
    public record CritereNote(Long id, String libelle, int ponderation, BigDecimal note, Instant modifieeLe) {
    }

    /**
     * @param date date de la soutenance, à l'heure de N'Djamena, comme les heures
     * @param ouverte l'heure de début est atteinte : la saisie est possible
     * @param valideeLe date de la validation des notes (US-52), qui ferme la saisie ; null si elles sont modifiables
     * @param versionGrille null si la filière n'a pas de grille ; la liste des critères est alors vide
     */
    public record FicheNotes(Long soutenanceId, String filiereCode, String projet, List<String> etudiants,
            LocalDate date, LocalTime heureDebut, LocalTime heureFin, String salle, RoleJury role, boolean ouverte,
            Instant valideeLe, Long versionGrille, List<CritereNote> criteres) {
    }
}
