package td.insta.pfe.commun;

import java.time.LocalDate;
import java.time.ZoneId;

/** L'INSTA est à Abéché : les dates (limites, exports) s'entendent à l'heure de N'Djamena. */
public final class Fuseau {

    public static final ZoneId TCHAD = ZoneId.of("Africa/Ndjamena");

    private Fuseau() {
    }

    public static LocalDate aujourdhui() {
        return LocalDate.now(TCHAD);
    }
}
