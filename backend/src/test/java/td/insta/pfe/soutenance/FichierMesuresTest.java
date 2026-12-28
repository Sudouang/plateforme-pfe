package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Le CSV des mesures de l'US-47 : chaque ligne est écrite tout de suite, et une reprise ne refait pas
 * les mesures déjà écrites. Le plan des mesures est le même pour une même graine d'ordre.
 */
class FichierMesuresTest {

    private static final List<String> COLONNES = List.of("taille", "graine", "duree");
    private static final List<String> CLE = List.of("taille", "graine");

    @TempDir
    Path dossier;

    @Test
    void chaqueLigneEstSurLeDisqueDesQuElleEstEcrite() throws IOException {
        Path csv = dossier.resolve("mesures.csv");
        FichierMesures fichier = new FichierMesures(csv, COLONNES, CLE);
        fichier.commencer(List.of("commit abc", "graine d'ordre 47 "));
        fichier.ecrire(List.of("20", "1", "512"));

        assertThat(Files.readAllLines(csv, StandardCharsets.UTF_8)).containsExactly(
                "# session 1 commit abc ; graine d'ordre 47 ", "session;taille;graine;duree", "1;20;1;512");
        assertThat(fichier.faite(List.of("20", "1"))).isTrue();
        assertThat(fichier.faite(List.of("20", "2"))).isFalse();
    }

    @Test
    void uneRepriseGardeLesLignesFaitesEtOuvreUneNouvelleSession() throws IOException {
        Path csv = dossier.resolve("mesures.csv");
        FichierMesures premiere = new FichierMesures(csv, COLONNES, CLE);
        premiere.commencer(List.of("graine d'ordre 47 "));
        premiere.ecrire(List.of("20", "1", "512"));

        FichierMesures reprise = new FichierMesures(csv, COLONNES, CLE);
        assertThat(reprise.session()).isEqualTo(2);
        assertThat(reprise.conditions()).containsExactly("# session 1 graine d'ordre 47 ");
        assertThat(reprise.faite(List.of("20", "1"))).isTrue();
        reprise.commencer(List.of("reprise"));
        reprise.ecrire(List.of("20", "2", "498"));

        assertThat(Files.readAllLines(csv, StandardCharsets.UTF_8)).containsExactly(
                "# session 1 graine d'ordre 47 ", "session;taille;graine;duree", "1;20;1;512",
                "# session 2 reprise", "2;20;2;498");
    }

    @Test
    void desColonnesDifferentesOuUneValeurAvecUnSeparateurSontRefusees() throws IOException {
        Path csv = dossier.resolve("mesures.csv");
        Files.write(csv, List.of("session;autre"), StandardCharsets.UTF_8);
        assertThatThrownBy(() -> new FichierMesures(csv, COLONNES, CLE)).isInstanceOf(IllegalStateException.class);

        FichierMesures fichier = new FichierMesures(dossier.resolve("neuf.csv"), COLONNES, CLE);
        assertThatThrownBy(() -> fichier.ecrire(List.of("20", "1;2", "5")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> fichier.ecrire(List.of("20", "1"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FichierMesures(csv, COLONNES, List.of("absente")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lePlanDesMesuresDependDeLaGraineDOrdreEtCouvreChaqueReglage() {
        List<ComparaisonAlgorithmesTest.Mesure> plan = ComparaisonAlgorithmesTest.plan(47);
        // Par jeu : 5 glouton et 3 graines × 4 réglages ; 5 jeux par taille du critère et le jeu difficile.
        assertThat(plan).hasSize(16 * (5 + 3 * 4)).isEqualTo(ComparaisonAlgorithmesTest.plan(47))
                .isNotEqualTo(ComparaisonAlgorithmesTest.plan(48));
        Set<List<String>> cles = new HashSet<>();
        plan.forEach(m -> cles.add(m.cle()));
        assertThat(cles).hasSameSizeAs(plan);
        assertThat(plan).filteredOn(m -> m.taille().equals("difficile")).hasSize(17);
        assertThat(plan).filteredOn(m -> m.reglage().equals("production")).hasSize(48);
    }
}
