package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Grille de saisie des disponibilités (US-40) : des cases de 30 minutes, sur les jours où au moins
 * une filière a des créneaux, et seulement aux heures qui recouvrent un de ces créneaux (une pause
 * de midi commune à toutes les filières n'apparaît donc pas).
 */
final class Grille {

    static final int PAS_MINUTES = 30;
    private static final int FIN_DE_JOURNEE = 24 * 60 - 1;

    private Grille() {
    }

    /** Début de chaque case de 30 min, par jour, d'après les créneaux de toutes les filières. */
    static SortedMap<LocalDate, List<LocalTime>> cases(Collection<Plage> creneaux) {
        SortedMap<LocalDate, List<Plage>> parJour = new TreeMap<>();
        creneaux.forEach(c -> parJour.computeIfAbsent(c.date(), d -> new ArrayList<>()).add(c));
        SortedMap<LocalDate, List<LocalTime>> grille = new TreeMap<>();
        parJour.forEach((jour, liste) -> {
            int debut = liste.stream().mapToInt(c -> minutes(c.debut())).min().orElseThrow();
            int fin = liste.stream().mapToInt(c -> minutes(c.fin())).max().orElseThrow();
            List<LocalTime> debuts = new ArrayList<>();
            for (int m = debut - debut % PAS_MINUTES; m < fin; m += PAS_MINUTES) {
                Plage laCase = laCase(jour, heure(m));
                if (liste.stream().anyMatch(c -> c.chevauche(laCase))) {
                    debuts.add(laCase.debut());
                }
            }
            grille.put(jour, debuts);
        });
        return grille;
    }

    /** La case de 30 min qui commence à cette heure. */
    static Plage laCase(LocalDate jour, LocalTime debut) {
        return new Plage(jour, debut, heure(Math.min(minutes(debut) + PAS_MINUTES, FIN_DE_JOURNEE)));
    }

    /** Réunit les cases cochées d'un jour en plages : deux cases qui se suivent font une seule plage. */
    static List<Plage> fusionner(LocalDate jour, Collection<LocalTime> debuts) {
        List<Plage> plages = new ArrayList<>();
        for (LocalTime debut : new TreeSet<>(debuts)) {
            Plage laCase = laCase(jour, debut);
            Plage derniere = plages.isEmpty() ? null : plages.getLast();
            if (derniere != null && derniere.fin().equals(laCase.debut())) {
                plages.set(plages.size() - 1, new Plage(jour, derniere.debut(), laCase.fin()));
            } else {
                plages.add(laCase);
            }
        }
        return plages;
    }

    private static int minutes(LocalTime t) {
        return t.getHour() * 60 + t.getMinute();
    }

    private static LocalTime heure(int minutes) {
        return LocalTime.of(minutes / 60, minutes % 60);
    }
}
