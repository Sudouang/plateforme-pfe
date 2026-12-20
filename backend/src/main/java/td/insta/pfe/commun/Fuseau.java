package td.insta.pfe.commun;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** L'INSTA est à Abéché : les dates (limites, exports) s'entendent à l'heure de N'Djamena. */
public final class Fuseau {

    public static final ZoneId TCHAD = ZoneId.of("Africa/Ndjamena");

    private Fuseau() {
    }

    public static LocalDate aujourdhui() {
        return aujourdhui(Clock.systemUTC());
    }

    /**
     * Le jour calendaire à N'Djamena à l'instant donné par l'horloge, quel que soit le fuseau de
     * celle-ci (celui du serveur, souvent UTC). Sert aux tests autour de minuit (US-66).
     */
    public static LocalDate aujourdhui(Clock horloge) {
        return LocalDate.ofInstant(horloge.instant(), TCHAD);
    }
}
