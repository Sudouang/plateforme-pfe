package td.insta.pfe.commun.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** US-46 : aucun caractère ne disparaît en silence d'un PDF écrit en Helvetica Cp1252. */
@ExtendWith(OutputCaptureExtension.class)
class TextePdfTest {

    @Test
    void lesCaracteresFrancaisDeCp1252RestentTelsQuels(CapturedOutput sortie) {
        String francais = "Élève « œuvre » – l’été… 20 € ; ÀÇÉÈÊËÎÏÔÙÛÜŸ àâçéèêëîïôùûüÿ\nfin\tok";
        assertThat(TextePdf.cp1252(francais)).isEqualTo(francais);
        assertThat(sortie.getOut()).doesNotContain("remplacé");
    }

    @Test
    void lEspaceFineEtLeTraitDUnionInsecablesSontRemplacesSansAvertissement(CapturedOutput sortie) {
        assertThat(TextePdf.cp1252("8\u202Fh\u202F00 nœud\u2011relais")).isEqualTo("8\u00A0h\u00A000 nœud-relais");
        assertThat(sortie.getOut()).doesNotContain("remplacé");
    }

    @Test
    void unAccentDecomposeEstRecomposeAvantLeControle() {
        assertThat(TextePdf.cp1252("e\u0301te\u0301")).isEqualTo("été");
    }

    @Test
    void toutAutreCaractereAbsentDevientUnPointDInterrogationSignaleParSonSeulCode(CapturedOutput sortie) {
        assertThat(TextePdf.cp1252("Délai ≤ 5 s, محمد, 😀, \u0007")).isEqualTo("Délai ? 5 s, ????, ?, ?");
        assertThat(sortie.getOut()).contains("U+2264", "U+0645", "U+062D", "U+062F", "U+1F600", "U+0007")
                .doesNotContain("Délai");
    }

    @Test
    void unTexteVideOuAbsentResteTelQuel() {
        assertThat(TextePdf.cp1252(null)).isNull();
        assertThat(TextePdf.cp1252("")).isEmpty();
    }

    @Test
    void laPasseQuiCompteLesPagesNeSignaleRien(CapturedOutput sortie) {
        TextePdf.silencieux(() -> TextePdf.cp1252("≤"));
        assertThat(sortie.getOut()).doesNotContain("U+2264");
        TextePdf.cp1252("≤");
        assertThat(sortie.getOut()).contains("U+2264");
    }
}
