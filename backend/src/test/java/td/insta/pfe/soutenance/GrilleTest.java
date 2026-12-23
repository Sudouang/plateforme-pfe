package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** US-40 : grille de 30 minutes et regroupement des cases cochées en plages. */
class GrilleTest {

    private static final LocalDate LUNDI = LocalDate.of(2026, 6, 15);

    private static LocalTime h(String texte) {
        return LocalTime.parse(texte);
    }

    private static List<Plage> creneaux(int duree, String debut, String fin, String pauseDebut, String pauseFin) {
        return new Reglages(LUNDI, LUNDI, h(debut), h(fin), duree, Set.of(DayOfWeek.MONDAY),
                pauseDebut == null ? null : h(pauseDebut), pauseFin == null ? null : h(pauseFin)).creneaux();
    }

    @Test
    void lesCasesCouvrentLaJourneeSaufLaPauseDeMidi() {
        var grille = Grille.cases(creneaux(45, "08:00", "17:00", "12:00", "13:00"));

        assertThat(grille).containsOnlyKeys(LUNDI);
        List<LocalTime> debuts = grille.get(LUNDI);
        // Le dernier créneau du matin (11:00-11:45) touche la case 11:30 ; rien de 12:00 à 13:00.
        assertThat(debuts).startsWith(h("08:00"), h("08:30")).contains(h("11:30"), h("13:00"))
                .doesNotContain(h("12:00"), h("12:30")).endsWith(h("16:30")).hasSize(16);
    }

    @Test
    void desCreneauxDeDeuxFilieresSontReunisSurUneSeuleGrille() {
        List<Plage> tous = new ArrayList<>(creneaux(45, "08:00", "10:15", null, null));
        tous.addAll(creneaux(60, "14:00", "16:00", null, null));

        assertThat(Grille.cases(tous).get(LUNDI)).containsExactly(h("08:00"), h("08:30"), h("09:00"), h("09:30"),
                h("10:00"), h("14:00"), h("14:30"), h("15:00"), h("15:30"));
    }

    @Test
    void unCreneauQuiNeCommencePasSurLaDemiHeureOuvreLaCasePrecedente() {
        var grille = Grille.cases(List.of(new Plage(LUNDI, h("08:15"), h("09:00"))));

        assertThat(grille.get(LUNDI)).containsExactly(h("08:00"), h("08:30"));
    }

    @Test
    void lesCasesQuiSeSuiventFormentUneSeulePlage() {
        List<Plage> plages = Grille.fusionner(LUNDI, List.of(h("09:00"), h("08:00"), h("08:30"), h("14:00")));

        assertThat(plages).containsExactly(new Plage(LUNDI, h("08:00"), h("09:30")),
                new Plage(LUNDI, h("14:00"), h("14:30")));
        assertThat(Grille.fusionner(LUNDI, List.of())).isEmpty();
    }

    @Test
    void uneCaseEnFinDeJourneeNeDepassePasMinuit() {
        assertThat(Grille.laCase(LUNDI, h("23:30")).fin()).isEqualTo(h("23:59"));
    }

    @Test
    void unePlageCouvreUnCreneauSeulementSIlTientEntierementDedans() {
        Plage plage = new Plage(LUNDI, h("08:00"), h("09:30"));

        assertThat(plage.contient(new Plage(LUNDI, h("08:45"), h("09:30")))).isTrue();
        assertThat(plage.contient(new Plage(LUNDI, h("08:00"), h("09:00")))).isTrue();
        assertThat(plage.contient(new Plage(LUNDI, h("09:00"), h("10:00")))).isFalse();
        assertThat(plage.contient(new Plage(LUNDI.plusDays(1), h("08:00"), h("08:45")))).isFalse();
    }
}
