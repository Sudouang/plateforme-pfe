package td.insta.pfe.similarite;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Rend leurs accents aux mots communs d'une {@link Ressemblance} (US-57) : le calcul les compare sans accent, mais
 * « electricite » se lit mal à l'écran. Le score n'en dépend pas.
 */
public final class MotsAffiches {

    private static final Pattern SEPARATEURS = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

    private MotsAffiches() {
    }

    /** Les mots communs, en minuscules, tels qu'ils sont écrits dans la référence. */
    public static List<String> de(Ressemblance ressemblance) {
        TexteSujet t = ressemblance.reference();
        Map<String, String> ecrits = new HashMap<>();
        for (String partie : new String[] { t.titre(), t.description(), t.objectifs() }) {
            for (String mot : SEPARATEURS.split(partie == null ? "" : partie)) {
                ecrits.putIfAbsent(MotsFrancais.sansAccents(mot), mot.toLowerCase(Locale.FRENCH));
            }
        }
        return ressemblance.motsCommuns().stream().map(m -> ecrits.getOrDefault(m, m)).toList();
    }
}
