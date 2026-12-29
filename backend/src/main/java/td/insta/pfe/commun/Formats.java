package td.insta.pfe.commun;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Dates écrites en toutes lettres dans les messages et les documents : « 15 mars 2026 ». */
public final class Formats {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter
            .ofPattern("d MMMM yyyy 'à' H 'h' mm", Locale.FRENCH).withZone(Fuseau.TCHAD);

    private Formats() {
    }

    public static String date(LocalDate d) {
        return d.format(DATE);
    }

    /** « 12 juin 2027 à 10 h 15 », à l'heure de N'Djamena. */
    public static String dateHeure(Instant instant) {
        return DATE_HEURE.format(instant);
    }
}
