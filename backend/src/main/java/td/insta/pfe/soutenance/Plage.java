package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Un jour et un intervalle d'heures [début, fin[ : créneau à créer ou à comparer (US-39), plage de
 * disponibilité (US-40).
 */
public record Plage(LocalDate date, LocalTime debut, LocalTime fin) {

    /**
     * Vrai si les deux plages ont lieu le même jour et partagent un instant. Deux plages qui se
     * suivent (l'une finit quand l'autre commence) ne se chevauchent pas.
     */
    public boolean chevauche(Plage autre) {
        return date.equals(autre.date) && debut.isBefore(autre.fin) && autre.debut.isBefore(fin);
    }

    /** Vrai si l'autre plage tient entièrement dans celle-ci, bornes comprises. */
    public boolean contient(Plage autre) {
        return date.equals(autre.date) && !autre.debut.isBefore(debut) && !autre.fin.isAfter(fin);
    }
}
