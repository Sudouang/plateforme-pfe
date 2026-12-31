package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Temps de calcul de l'US-57, mesuré en local et non dans la CI.
 *
 * <pre>./mvnw test -Dtest=MesuresSimilariteTest -Dmesures=true</pre>
 */
@EnabledIfSystemProperty(named = "mesures", matches = "true")
class MesuresSimilariteTest {

    private static final int ESSAIS = 21;

    private final MesureSimilarite mesure = new MotsPonderes();

    @Test
    void mesurerLeTemps() {
        chronometrer(1000, 1); // échauffement de Java, non retenu
        for (int references : new int[] { 1, 5, 20, 200, 1000 }) {
            for (int compares : new int[] { 1, 30 }) {
                double[] ms = chronometrer(references, compares);
                System.out.printf(Locale.ROOT, "%d sujets passés, %d comparés : médiane %.1f ms, maximum %.1f ms%n",
                        references, compares, ms[ESSAIS / 2], ms[ESSAIS - 1]);
                assertThat(ms[ESSAIS / 2]).isLessThan(2000);
            }
        }
    }

    private double[] chronometrer(int references, int compares) {
        List<TexteSujet> passes = CorpusEssai.sujets(references);
        List<TexteSujet> nouveaux = CorpusEssai.sujets(compares).stream()
                .map(s -> new TexteSujet("nouveau:" + s.cle(), s.titre(), s.description(), s.objectifs())).toList();
        double[] ms = new double[ESSAIS];
        for (int i = 0; i < ESSAIS; i++) {
            long debut = System.nanoTime();
            MesureSimilarite.Index index = mesure.indexer(passes);
            for (TexteSujet s : nouveaux) {
                assertThat(index.comparer(s)).hasSize(references);
            }
            ms[i] = (System.nanoTime() - debut) / 1e6;
        }
        Arrays.sort(ms);
        return ms;
    }
}
