package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Réglages d'une période de soutenances (US-39) et génération de ses créneaux. Aucune pause
 * entre deux créneaux ; une pause de midi facultative qu'aucun créneau ne chevauche (H-10).
 *
 * @param pauseDebut début de la pause de midi, ou {@code null} s'il n'y en a pas
 * @param pauseFin fin de la pause de midi, ou {@code null} s'il n'y en a pas
 */
public record Reglages(LocalDate dateDebut, LocalDate dateFin, LocalTime heureDebut, LocalTime heureFin,
        int dureeMinutes, Set<DayOfWeek> jours, LocalTime pauseDebut, LocalTime pauseFin) {

    public boolean avecPause() {
        return pauseDebut != null;
    }

    /**
     * Créneaux de chaque jour retenu, du début à la fin de la journée, sans dépasser l'heure de
     * fin (H-06). Un créneau qui chevaucherait la pause commence à la fin de la pause.
     */
    public List<Plage> creneaux() {
        List<Plage> plages = new ArrayList<>();
        for (LocalDate d = dateDebut; !d.isAfter(dateFin); d = d.plusDays(1)) {
            if (jours.contains(d.getDayOfWeek())) {
                ajouterJournee(d, plages);
            }
        }
        return plages;
    }

    private void ajouterJournee(LocalDate jour, List<Plage> plages) {
        Plage pause = avecPause() ? new Plage(jour, pauseDebut, pauseFin) : null;
        LocalTime debut = heureDebut;
        // La comparaison avec le début de la plage évite de boucler si l'heure passe minuit.
        while (!debut.plusMinutes(dureeMinutes).isAfter(heureFin) && debut.plusMinutes(dureeMinutes).isAfter(debut)) {
            Plage plage = new Plage(jour, debut, debut.plusMinutes(dureeMinutes));
            if (pause != null && plage.chevauche(pause)) {
                debut = pauseFin;
                continue;
            }
            plages.add(plage);
            debut = plage.fin();
        }
    }
}
