package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import td.insta.pfe.soutenance.ScoreSouple.Penalites;

/**
 * Mesures longues de l'US-42, faites en local et non dans la CI : glouton et Timefold, réglé comme en
 * production (25 s au plus, arrêt après 10 s sans amélioration), sur les quatre jeux. Résultats dans
 * {@code target/mesures/planning.csv}, comparés selon {@link BilanPlanning#DU_MEILLEUR}.
 *
 * <pre>./mvnw test -Dtest=MesuresPlanningTest -Dmesures=true</pre>
 */
@EnabledIfSystemProperty(named = "mesures", matches = "true")
class MesuresPlanningTest {

    private final CompositionJury composition = new CompositionJury();
    private final AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
    private final VerificateurContraintes verificateur = new VerificateurContraintes(composition);
    private final SolveurTimefold timefold = new SolveurTimefold(glouton, verificateur, 1, 2, 4, 1, 25, 10, 42);

    @Test
    void mesurerLesQuatreJeux() throws IOException {
        List<String> lignes = new ArrayList<>();
        lignes.add("jeu;algorithme;soutenances;placees;violations;c07;c08;c09;c10;total;duree_ms;meilleur");
        for (String jeu : List.of("20", "50", "100", "difficile")) {
            ProblemePlanning probleme = JeuxPlanning.jeu(jeu);
            ResultatPlanning g = glouton.resoudre(probleme);
            ResultatPlanning t = timefold.resoudre(probleme);
            BilanPlanning bg = BilanPlanning.de(probleme, g, verificateur, timefold.poids());
            BilanPlanning bt = BilanPlanning.de(probleme, t, verificateur, timefold.poids());
            int ordre = BilanPlanning.DU_MEILLEUR.compare(bt, bg);
            String meilleur = ordre < 0 ? "Timefold" : ordre > 0 ? "glouton" : "égalité";
            lignes.add(ligne(jeu, "glouton", probleme, bg, g.dureeMs(), meilleur));
            lignes.add(ligne(jeu, "Timefold", probleme, bt, t.dureeMs(), meilleur));
            assertThat(bt.violations()).isZero();
            assertThat(bt.auMoinsAussiBonQue(bg)).isTrue();
        }
        Path csv = Path.of("target", "mesures", "planning.csv");
        Files.createDirectories(csv.getParent());
        Files.write(csv, lignes);
        lignes.forEach(System.out::println);
    }

    private static String ligne(String jeu, String algorithme, ProblemePlanning probleme, BilanPlanning b, long duree,
            String meilleur) {
        Penalites p = b.penalites();
        return String.join(";", jeu, algorithme, String.valueOf(probleme.projets().size()), String.valueOf(b.placees()),
                String.valueOf(b.violations()), String.valueOf(p.equilibre()), String.valueOf(p.trous()),
                String.valueOf(p.specialite()), String.valueOf(p.salles()), String.valueOf(b.total()),
                String.valueOf(duree), meilleur);
    }
}
