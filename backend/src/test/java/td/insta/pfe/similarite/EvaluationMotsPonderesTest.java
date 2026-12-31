package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import td.insta.pfe.similarite.PairesEvaluees.Bilan;
import td.insta.pfe.similarite.PairesEvaluees.Paire;

/** Refait l'évaluation de l'US-57 sur les 80 paires classées par l'étudiant. */
class EvaluationMotsPonderesTest {

    private final MesureSimilarite mesure = new MotsPonderes();

    @Test
    void leSeuilConseilleVientDeLaPremiereMoitie() {
        List<Paire> paires = PairesEvaluees.moitie(1, mesure);
        assertThat(PairesEvaluees.meilleurSeuil(paires)).isEqualTo(MotsPonderes.SEUIL_CONSEILLE);
        assertThat(PairesEvaluees.auSeuil(paires, MotsPonderes.SEUIL_CONSEILLE)).isEqualTo(new Bilan(10, 6, 3, 21));
        assertThat(Bilan.de(paires, Paire::memeTitre)).isEqualTo(new Bilan(0, 16, 0, 24));
    }

    /** Mesurée une seule fois, le seuil déjà fixé : ces nombres ne servent pas à le changer. */
    @Test
    void laSecondeMoitieMesureLeSeuilDejaChoisi() {
        List<Paire> paires = PairesEvaluees.moitie(2, mesure);
        Bilan bilan = PairesEvaluees.auSeuil(paires, MotsPonderes.SEUIL_CONSEILLE);
        assertThat(bilan).isEqualTo(new Bilan(10, 7, 3, 20));
        assertThat(bilan.precision()).isCloseTo(0.769, within(0.001));
        assertThat(bilan.rappel()).isCloseTo(0.588, within(0.001));
        assertThat(bilan.f1()).isCloseTo(0.667, within(0.001));
        assertThat(Bilan.de(paires, Paire::memeTitre)).isEqualTo(new Bilan(0, 17, 0, 23));
    }

    @Test
    void toutesLesCopiesSontTrouveesEtLesReformulationsSouventManquees() {
        assertThat(bilanParOrigine("base/copie")).isEqualTo(new Bilan(10, 0, 0, 0));
        assertThat(bilanParOrigine("base/reformulation")).isEqualTo(new Bilan(7, 9, 0, 0));
        assertThat(bilanParOrigine("copie/reformulation")).isEqualTo(new Bilan(3, 3, 0, 0));
        assertThat(bilanParOrigine("base/voisin")).isEqualTo(new Bilan(0, 0, 6, 0));
        assertThat(bilanParOrigine("même domaine")).isEqualTo(new Bilan(0, 0, 0, 22));
        assertThat(bilanParOrigine("sans rapport")).isEqualTo(new Bilan(0, 1, 0, 19));
    }

    /** Les deux moitiés réunies, pour une origine. */
    private Bilan bilanParOrigine(String origine) {
        List<Paire> paires = Stream.of(1, 2).flatMap(m -> PairesEvaluees.moitie(m, mesure).stream())
                .filter(p -> p.origine().equals(origine)).toList();
        return PairesEvaluees.auSeuil(paires, MotsPonderes.SEUIL_CONSEILLE);
    }
}
