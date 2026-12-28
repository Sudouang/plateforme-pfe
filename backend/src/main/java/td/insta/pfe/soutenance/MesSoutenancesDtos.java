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
     * @param planifiee {@code false} pour un projet non placé dans un planning publié : date, heures,
     *        salle et jury sont alors vides
     * @param date date de la soutenance, à l'heure du Tchad, comme les heures
     * @param role rôle de la personne en minuscules (« président », « invité(e), encadrant du projet ») ;
     *        {@code null} pour un étudiant
     * @param passee l'heure de fin est atteinte, à l'heure de N'Djamena
     */
    public record MaSoutenance(String filiereCode, String filiereNom, boolean planifiee, LocalDate date,
            LocalTime heureDebut, LocalTime heureFin, String salle, String projet, List<String> etudiants,
            List<MembreVue> jury, String role, boolean passee) {
    }

    /** Un membre du jury : son rôle en minuscules et son nom. */
    public record MembreVue(String role, String nom) {
    }
}
