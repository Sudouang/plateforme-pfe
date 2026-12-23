package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** Génération des créneaux d'une période (US-39), sans base de données. */
class ReglagesTest {

    /** Un lundi quelconque : la semaine qui suit va du lundi 5 au dimanche 11 janvier 2027. */
    private static final LocalDate LUNDI = LocalDate.of(2027, 1, 4);
    private static final Set<DayOfWeek> SEMAINE = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    @Test
    void parDefautDouzeCreneauxDe45MinutesParJourOuvre() {
        List<Plage> plages = reglages(LUNDI, LUNDI.plusDays(6), SEMAINE, null, null).creneaux();

        assertThat(plages).hasSize(5 * 12);
        assertThat(plages).extracting(p -> p.date().getDayOfWeek()).doesNotContain(DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY);
        assertThat(plages.getFirst()).isEqualTo(new Plage(LUNDI, heure(8, 0), heure(8, 45)));
        // Le dernier créneau finit à 17 h pile, sans la dépasser.
        assertThat(plages.get(11)).isEqualTo(new Plage(LUNDI, heure(16, 15), heure(17, 0)));
    }

    @Test
    void sansPauseLesCreneauxSeSuiventSansTrou() {
        List<Plage> jour = reglages(LUNDI, LUNDI, SEMAINE, null, null).creneaux();
        for (int i = 1; i < jour.size(); i++) {
            assertThat(jour.get(i).debut()).isEqualTo(jour.get(i - 1).fin());
        }
    }

    @Test
    void aucunCreneauNeChevaucheLaPauseDeMidi() {
        List<Plage> jour = reglages(LUNDI, LUNDI, SEMAINE, heure(12, 0), heure(13, 0)).creneaux();

        Plage pause = new Plage(LUNDI, heure(12, 0), heure(13, 0));
        assertThat(jour).noneMatch(p -> p.chevauche(pause));
        // Le matin s'arrête à 11 h 45 (11 h 45 – 12 h 30 chevaucherait) ; l'après-midi reprend à 13 h.
        assertThat(jour).extracting(Plage::debut).containsExactly(heure(8, 0), heure(8, 45), heure(9, 30),
                heure(10, 15), heure(11, 0), heure(13, 0), heure(13, 45), heure(14, 30), heure(15, 15),
                heure(16, 0));
    }

    @Test
    void leSamediEtLeDimanchePeuventEtreRetenus() {
        Set<DayOfWeek> weekEnd = EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
        List<Plage> plages = reglages(LUNDI, LUNDI.plusDays(6), weekEnd, null, null).creneaux();

        assertThat(plages).hasSize(2 * 12);
        assertThat(plages).extracting(Plage::date).containsOnly(LUNDI.plusDays(5), LUNDI.plusDays(6));
    }

    @Test
    void uneDureePlusLongueQueLaJourneeNeDonneAucunCreneau() {
        Reglages r = new Reglages(LUNDI, LUNDI, heure(8, 0), heure(9, 0), 90, SEMAINE, null, null);
        assertThat(r.creneaux()).isEmpty();
    }

    @Test
    void neDepassePasMinuit() {
        Reglages r = new Reglages(LUNDI, LUNDI, heure(22, 30), heure(23, 59), 45, SEMAINE, null, null);
        assertThat(r.creneaux()).containsExactly(new Plage(LUNDI, heure(22, 30), heure(23, 15)));
    }

    private static Reglages reglages(LocalDate debut, LocalDate fin, Set<DayOfWeek> jours, LocalTime pauseDebut,
            LocalTime pauseFin) {
        return new Reglages(debut, fin, heure(8, 0), heure(17, 0), 45, jours, pauseDebut, pauseFin);
    }

    private static LocalTime heure(int h, int m) {
        return LocalTime.of(h, m);
    }
}
