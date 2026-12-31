package td.insta.pfe.modele;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Toute la chaîne avec un modèle minuscule, fabriqué par {@code fabriquer.py} : la CI ne télécharge rien. */
class ModeleLangueTest {

    static final Path MINUSCULE = Path.of("src/test/resources/modele");

    @TempDir
    private Path vide;

    @Test
    void deuxTextesProchesOntDesVecteursProches() throws IOException {
        try (ModeleLangue modele = ModeleLangue.ouvrir(MINUSCULE, 16)) {
            float[] chat = modele.lire("Chat");
            assertThat(ModeleLangue.cosinus(chat, chat)).isCloseTo(1, within(1e-6));
            assertThat(ModeleLangue.cosinus(chat, modele.lire("chien"))).isCloseTo(0.96, within(1e-6));
            assertThat(ModeleLangue.cosinus(chat, modele.lire("réseau"))).isCloseTo(0, within(1e-6));
            // La moyenne des deux mots : (4,3,0) et (0,0,5), à 45 degrés de « chat ».
            assertThat(ModeleLangue.cosinus(chat, modele.lire("chat réseau"))).isCloseTo(Math.sqrt(0.5), within(1e-6));
        }
    }

    @Test
    void unTexteTropLongEstCoupe() throws IOException {
        try (ModeleLangue modele = ModeleLangue.ouvrir(MINUSCULE, 4)) {
            assertThat(modele.morceaux("chat chien chat chien chat")).isEqualTo(4);
            assertThat(modele.lire("chat chien réseau réseau")).containsExactly(modele.lire("chat chien"));
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "0", "false" })
    void leModeleResteFermeSiLaTelemetrieNEstPasCoupee(String valeur) {
        assertThatThrownBy(() -> ModeleLangue.exigerSansTelemetrie(valeur)).isInstanceOf(IOException.class)
                .hasMessageContaining("ORT_DISABLE_TELEMETRY=1");
    }

    @Test
    void unModeleIllisibleEstRefuse() throws IOException {
        Files.copy(MINUSCULE.resolve("tokenizer.json"), vide.resolve("tokenizer.json"));
        Files.writeString(vide.resolve("model.onnx"), "ceci n'est pas un modèle");
        assertThatThrownBy(() -> ModeleLangue.ouvrir(vide, 16)).isInstanceOf(IOException.class)
                .hasMessageContaining("illisible");
    }

    @Test
    void lApplicationMarcheAvecOuSansModele() {
        ModeleLocal sans = new ModeleLocal("", 16);
        sans.ouvrir();
        assertThat(sans.pret()).isEmpty();
        sans.fermer();

        ModeleLocal absent = new ModeleLocal(vide.resolve("absent").toString(), 16);
        absent.ouvrir();
        assertThat(absent.pret()).isEmpty();

        ModeleLocal avec = new ModeleLocal(MINUSCULE.toString(), 16);
        avec.ouvrir();
        assertThat(avec.pret()).isPresent();
        avec.fermer();
    }
}
