package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import td.insta.pfe.soutenance.ScoreSouple.Engagement;
import td.insta.pfe.soutenance.ScoreSouple.Journee;
import td.insta.pfe.soutenance.ScoreSouple.Penalites;
import td.insta.pfe.soutenance.ScoreSouple.Poids;

/** US-42 : les contraintes souples C-07 à C-10, communes au glouton et à Timefold. */
class ScoreSoupleTest {

    private static final LocalDate LUNDI = LocalDate.of(2026, 6, 15);
    private static final Journee AVEC_PAUSE = new Journee(60, LocalTime.of(12, 0), LocalTime.of(13, 0));
    private static final Journee SANS_PAUSE = new Journee(60, null, null);

    private static Engagement a(int heure, long salle) {
        return new Engagement(new Plage(LUNDI, LocalTime.of(heure, 0), LocalTime.of(heure + 1, 0)), salle);
    }

    @Test
    void c07CompteLeCoutDUnJuryDePlusSelonLaChargeDejaPortee() {
        assertThat(ScoreSouple.equilibre(0, 1)).isEqualTo(1);
        assertThat(ScoreSouple.equilibre(2, 1)).isEqualTo(5);
        assertThat(ScoreSouple.equilibre(3, 2)).isEqualTo(16);
    }

    @Test
    void c08CompteLesCreneauxLibresEntreDeuxJurysDUneJournee() {
        assertThat(ScoreSouple.trous(List.of(a(8, 1), a(11, 1)), SANS_PAUSE)).isEqualTo(2);
        assertThat(ScoreSouple.trous(List.of(a(8, 1), a(9, 1)), SANS_PAUSE)).isZero();
    }

    @Test
    void laPauseDeMidiNEstPasUnTrou() {
        assertThat(ScoreSouple.trous(List.of(a(11, 1), a(13, 1)), AVEC_PAUSE)).isZero();
        assertThat(ScoreSouple.trous(List.of(a(11, 1), a(14, 1)), AVEC_PAUSE)).isEqualTo(1);
        assertThat(ScoreSouple.trous(List.of(a(11, 1), a(13, 1)), SANS_PAUSE)).isEqualTo(1);
    }

    @Test
    void lesJurysDesAutresFilieresComptentDansLesTrousEtLesSalles() {
        List<Engagement> ailleurs = List.of(a(8, 1), a(11, 1));

        assertThat(ScoreSouple.trousAjoutes(ailleurs, List.of(a(9, 2)), SANS_PAUSE)).isEqualTo(-1);
        assertThat(ScoreSouple.trousAjoutes(ailleurs, List.of(a(15, 1)), SANS_PAUSE)).isEqualTo(3);
        assertThat(ScoreSouple.changementsAjoutes(ailleurs, List.of(a(9, 2)))).isEqualTo(2);
        assertThat(ScoreSouple.changementsAjoutes(ailleurs, List.of(a(9, 1)))).isZero();
    }

    @Test
    void c09CompteLesMembresHorsDuDomaineSaufSiLeSujetNEnAPas() {
        List<Set<String>> membres = List.of(Set.of("reseaux"), Set.of());

        assertThat(ScoreSouple.horsDomaine("Réseaux", membres)).isEqualTo(1);
        assertThat(ScoreSouple.horsDomaine("Supervision des réseaux", membres)).isEqualTo(2);
        assertThat(ScoreSouple.horsDomaine(null, membres)).isZero();
        assertThat(ScoreSouple.horsDomaine("  ", membres)).isZero();
    }

    @Test
    void leTotalPondereLesQuatreContraintes() {
        assertThat(new Penalites(21, 1, 3, 0).total(Poids.DEFAUT)).isEqualTo(35);
        assertThat(new Penalites(1, 1, 1, 1).total(new Poids(1, 10, 100, 1000))).isEqualTo(1111);
    }

    @Test
    void lesOccupationsDesAutresFilieresSontRangeesParPersonne() {
        Plage huit = a(8, 1).plage();
        var parPersonne = ScoreSouple.engagementsDesAutresFilieres(
                List.of(new ProblemePlanning.Occupation(huit, 1, Set.of(5L, 6L))));

        assertThat(parPersonne.get(5L)).containsExactly(new Engagement(huit, 1));
        assertThat(parPersonne).containsOnlyKeys(5L, 6L);
    }
}
