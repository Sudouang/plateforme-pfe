package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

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
}
