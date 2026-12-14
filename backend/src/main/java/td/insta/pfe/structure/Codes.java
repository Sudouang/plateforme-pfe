package td.insta.pfe.structure;

import java.util.Locale;

final class Codes {

    private Codes() {
    }

    /** Les codes (GL, RT...) sont stockés en majuscules, sans espaces autour. */
    static String normaliser(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
