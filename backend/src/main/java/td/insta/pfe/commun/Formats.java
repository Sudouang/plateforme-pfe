package td.insta.pfe.commun;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Dates écrites en toutes lettres dans les messages : « 15 mars 2026 ». */
public final class Formats {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    private Formats() {
    }

    public static String date(LocalDate d) {
        return d.format(DATE);
    }
}
