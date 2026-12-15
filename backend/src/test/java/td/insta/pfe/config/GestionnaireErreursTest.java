package td.insta.pfe.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class GestionnaireErreursTest {

    @Test
    void deuxDecisionsSimultaneesDonnentUn409Lisible() {
        ProblemDetail p = new GestionnaireErreurs()
                .modificationConcurrente(new ObjectOptimisticLockingFailureException("Sujet", 1L));
        assertThat(p.getStatus()).isEqualTo(409);
        assertThat(p.getDetail()).startsWith("Quelqu'un d'autre vient de traiter cet élément.");
    }
}
