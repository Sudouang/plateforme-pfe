package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

/**
 * Chevauchement de deux créneaux (diagramme de classes, {@code Creneau.chevauche}) : il compare
 * le jour et les heures, pas l'identifiant, pour servir aux contraintes C-03 et C-04 du planning.
 */
class CreneauTest {

    private static final LocalDate JOUR = LocalDate.of(2027, 1, 4);

    @Test
    void deuxCreneauxQuiSeRecouvrentLeMemeJourSeChevauchent() {
        // Par exemple des créneaux de 45 min (une filière) et de 60 min (une autre).
        assertThat(creneau(JOUR, 8, 45, 9, 30).chevauche(creneau(JOUR, 9, 0, 10, 0))).isTrue();
        assertThat(creneau(JOUR, 9, 0, 10, 0).chevauche(creneau(JOUR, 8, 45, 9, 30))).isTrue();
        // L'un contient l'autre.
        assertThat(creneau(JOUR, 8, 0, 10, 0).chevauche(creneau(JOUR, 8, 30, 9, 0))).isTrue();
        // Les mêmes heures.
        assertThat(creneau(JOUR, 8, 0, 8, 45).chevauche(creneau(JOUR, 8, 0, 8, 45))).isTrue();
    }

    @Test
    void deuxCreneauxQuiSeSuiventNeSeChevauchentPas() {
        assertThat(creneau(JOUR, 8, 0, 8, 45).chevauche(creneau(JOUR, 8, 45, 9, 30))).isFalse();
        assertThat(creneau(JOUR, 8, 45, 9, 30).chevauche(creneau(JOUR, 8, 0, 8, 45))).isFalse();
    }

    @Test
    void lesMemesHeuresUnAutreJourNeSeChevauchentPas() {
        assertThat(creneau(JOUR, 8, 0, 8, 45).chevauche(creneau(JOUR.plusDays(1), 8, 0, 8, 45))).isFalse();
    }

    private static Creneau creneau(LocalDate jour, int h1, int m1, int h2, int m2) {
        return new Creneau(null, new Plage(jour, LocalTime.of(h1, m1), LocalTime.of(h2, m2)));
    }
}
