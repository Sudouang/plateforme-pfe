package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.structure.FiliereRepository;

/** US-78 : le fil des convocations retire toujours l'envoi des envois en cours, même après une erreur. */
class ExpediteurConvocationsTest {

    private final EnvoiConvocationsRepository envois = mock(EnvoiConvocationsRepository.class);
    private final EnvoisEnCours enCours = new EnvoisEnCours();
    private final ExpediteurConvocations expediteur = new ExpediteurConvocations(envois,
            mock(ConvocationRepository.class), mock(PlanningRepository.class), mock(FiliereRepository.class),
            mock(CourrielService.class), enCours,
            mock(PlatformTransactionManager.class), "http://localhost:4200/");

    @AfterEach
    void arreter() {
        expediteur.arreter();
    }

    @Test
    void lEnvoiNEstPlusEnCoursUneFoisTraiteOuEnErreur() throws InterruptedException {
        when(envois.findById(1L)).thenReturn(Optional.empty());
        when(envois.findById(2L)).thenThrow(new IllegalStateException("Base indisponible"));
        assertThat(enCours.prendre(1L)).isTrue();
        assertThat(enCours.prendre(1L)).isFalse();
        enCours.prendre(2L);

        expediteur.lancer(1L);
        expediteur.lancer(2L);
        for (int i = 0; i < 100 && (enCours.contient(1L) || enCours.contient(2L)); i++) {
            Thread.sleep(20);
        }
        assertThat(enCours.contient(1L)).isFalse();
        assertThat(enCours.contient(2L)).isFalse();
    }

    @Test
    void unEnvoiLanceApresLArretEstRetire() {
        expediteur.arreter();
        enCours.prendre(3L);
        expediteur.lancer(3L);
        assertThat(enCours.contient(3L)).isFalse();
    }
}
