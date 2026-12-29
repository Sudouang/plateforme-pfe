package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Réponse de la page « Mes soutenances » (US-48, H-29). Elle ne contient ni adresse e-mail, ni motif de
 * non-placement, ni pénalités : seulement ce que dit la convocation.
 */
public final class MesSoutenancesDtos {

    private MesSoutenancesDtos() {
    }

    /**
     * Une soutenance de la personne connectée.
     *
     * @param soutenanceId {@code null} pour un projet non placé ; le même avant et après la publication des
     *        résultats, pour ne donner aucun indice (US-53)
     * @param planifiee {@code false} pour un projet non placé dans un planning publié : date, heures,
     *        salle et jury sont alors vides
     * @param date date de la soutenance, à l'heure du Tchad, comme les heures
     * @param role rôle de la personne en minuscules (« président », « invité(e), encadrant du projet ») ;
     *        {@code null} pour un étudiant
     * @param aNoter la soutenance que la personne note, comme membre du jury (US-50) ; {@code null} pour un
     *        étudiant ou un encadrant externe invité (H-32)
     * @param commencee l'heure de début est atteinte : la saisie des notes est ouverte
     * @param passee l'heure de fin est atteinte, à l'heure de N'Djamena
     */
    public record MaSoutenance(Long soutenanceId, String filiereCode, String filiereNom, boolean planifiee,
            LocalDate date, LocalTime heureDebut, LocalTime heureFin, String salle, String projet, List<String> etudiants,
            List<MembreVue> jury, String role, Long aNoter, boolean commencee, boolean passee) {
    }

    /**
     * Les soutenances d'un étudiant pendant une année qui n'est plus active (US-54).
     *
     * @param annee libellé, « 2025-2026 »
     */
    public record AnneePrecedente(String annee, List<MaSoutenance> soutenances) {
    }

    /** Un membre du jury : son rôle en minuscules et son nom. */
    public record MembreVue(String role, String nom) {
    }
}
