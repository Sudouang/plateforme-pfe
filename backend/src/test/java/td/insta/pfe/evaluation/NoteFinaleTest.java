package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** US-51 : poids des critères de la grille, jurés à parts égales, un seul arrondi à la fin (H-35, H-36). */
class NoteFinaleTest {

    private static final List<Integer> GRILLE = List.of(30, 40, 20, 10);

    /** L'exemple calculé à la main dans le plan : 41,075 / 3 = 13,691666… */
    @Test
    void lExempleDuPlanDonne1369() {
        List<BigDecimal> president = notes("14.5", "12.25", "16", "13.25");
        List<BigDecimal> rapporteur = notes("12", "13.5", "14", "11.25");
        List<BigDecimal> encadrant = notes("15.25", "14", "15", "12");

        assertThat(NoteFinale.moyenne(GRILLE, president)).isEqualByComparingTo("13.775");
        assertThat(NoteFinale.moyenne(GRILLE, rapporteur)).isEqualByComparingTo("12.925");
        assertThat(NoteFinale.moyenne(GRILLE, encadrant)).isEqualByComparingTo("14.375");
        // Arrondir d'abord chaque juré (13,78 ; 12,93 ; 14,38) donnerait 13,70.
        assertThat(NoteFinale.calculer(GRILLE, List.of(president, rapporteur, encadrant))).isEqualTo("13.69");
    }

    @Test
    void lesBornesRestentExactes() {
        assertThat(finale(GRILLE, notes("0", "0", "0", "0"), 3)).isEqualTo("0.00");
        assertThat(finale(GRILLE, notes("20", "20", "20", "20"), 3)).isEqualTo("20.00");
    }

    @Test
    void laMoitieExacteVaVersLeHaut() {
        // 99 % de 12 et 1 % de 12,5 : exactement 12,005 pour chacun des trois jurés.
        assertThat(finale(List.of(99, 1), notes("12", "12.5"), 3)).isEqualTo("12.01");
        // Juste en dessous de la moitié : 12,0025.
        assertThat(finale(List.of(99, 1), notes("12", "12.25"), 3)).isEqualTo("12.00");
    }

    @Test
    void unVraiZeroCompteMaisUneCaseVideEmpecheLeCalcul() {
        List<Integer> deux = List.of(60, 40);
        assertThat(NoteFinale.calculer(deux, List.of(notes("10", "0"), notes("10", "10")))).isEqualTo("8.00");
        assertThat(NoteFinale.calculer(deux, List.of(notes("10", null), notes("10", "10")))).isNull();
        assertThat(NoteFinale.moyenne(deux, notes("10", null))).isNull();
    }

    @Test
    void sansCritereOuSansJureIlNYAPasDeNote() {
        assertThat(NoteFinale.calculer(List.of(), List.of(List.of()))).isNull();
        assertThat(NoteFinale.calculer(GRILLE, List.of())).isNull();
    }

    private static BigDecimal finale(List<Integer> grille, List<BigDecimal> notes, int jures) {
        return NoteFinale.calculer(grille, Collections.nCopies(jures, notes));
    }

    private static List<BigDecimal> notes(String... valeurs) {
        return Arrays.stream(valeurs).map(v -> v == null ? null : new BigDecimal(v)).toList();
    }
}
