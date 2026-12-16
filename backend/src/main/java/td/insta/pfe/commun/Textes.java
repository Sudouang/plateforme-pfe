package td.insta.pfe.commun;

import java.text.Normalizer;
import java.util.Locale;

/** Nettoyage et comparaison de textes saisis, partagés par les sujets et les binômes. */
public final class Textes {

    private Textes() {
    }

    /** Retire les espaces en trop, sans expression régulière (règle Sonar java:S8786). */
    public static String espaces(String texte) {
        StringBuilder sb = new StringBuilder(texte.length());
        boolean blanc = false;
        for (char c : texte.strip().toCharArray()) {
            if (Character.isWhitespace(c)) {
                blanc = true;
            } else {
                if (blanc) {
                    sb.append(' ');
                }
                sb.append(c);
                blanc = false;
            }
        }
        return sb.toString();
    }

    /** Minuscules, sans accents ni espaces en trop : « Énergie  Solaire » → « energie solaire ». */
    public static String normaliser(String texte) {
        if (texte == null) {
            return "";
        }
        String decompose = Normalizer.normalize(espaces(texte), Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(decompose.length());
        for (char c : decompose.toCharArray()) {
            if (Character.getType(c) != Character.NON_SPACING_MARK) {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }
}
