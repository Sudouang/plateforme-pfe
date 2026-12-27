package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/**
 * US-45 : une période, une disponibilité, une salle ou le sujet d'un groupe ne changent pas pendant
 * qu'un planning se publie, et inversement. Les transactions sont simulées par leurs synchronisations.
 */
class VerrouPublicationTest {

    private final VerrouPublication verrou = new VerrouPublication();

    @Test
    void uneModificationEnCoursFaitAttendrePuisRefuserLaPublication() throws Exception {
        CountDownLatch pris = new CountDownLatch(1);
        CountDownLatch fin = new CountDownLatch(1);
        CompletableFuture<Void> modification = CompletableFuture.runAsync(() -> dansUneTransaction(() -> {
            verrou.garderPendantLaTransaction();
            pris.countDown();
            attendre(fin);
        }));
        assertThat(pris.await(5, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> verrou.publier(() -> "publié")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Une période, des disponibilités ou une salle sont en cours de modification : "
                        + "réessayez dans un instant.");

        fin.countDown();
        modification.get(5, TimeUnit.SECONDS);
        assertThat(verrou.publier(() -> "publié")).isEqualTo("publié");
    }

    @Test
    void unePublicationEnCoursFaitRefuserUneModification() throws Exception {
        CountDownLatch pris = new CountDownLatch(1);
        CountDownLatch fin = new CountDownLatch(1);
        CompletableFuture<String> publication = CompletableFuture.supplyAsync(() -> verrou.publier(() -> {
            pris.countDown();
            attendre(fin);
            return "publié";
        }));
        assertThat(pris.await(5, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> dansUneTransaction(verrou::garderPendantLaTransaction))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Un planning de soutenances est en cours de publication : réessayez dans un instant.");

        fin.countDown();
        assertThat(publication.get(5, TimeUnit.SECONDS)).isEqualTo("publié");
        dansUneTransaction(verrou::garderPendantLaTransaction);
    }

    @Test
    void lesModificationsNeSeGenentPasEntreElles() {
        dansUneTransaction(() -> {
            verrou.garderPendantLaTransaction();
            verrou.garderPendantLaTransaction();
            // La même transaction peut ensuite publier : c'est le cas des tests d'intégration.
            assertThat(verrou.publier(() -> "publié")).isEqualTo("publié");
        });
    }

    @Test
    void horsTransactionLeVerrouNeSePrendPas() {
        assertThatThrownBy(verrou::garderPendantLaTransaction).isInstanceOf(IllegalStateException.class);
    }

    /** Exécute le travail comme une transaction : les synchronisations sont appelées à la fin. */
    private static void dansUneTransaction(Runnable travail) {
        TransactionSynchronizationManager.initSynchronization();
        try {
            travail.run();
        } finally {
            var synchronisations = TransactionSynchronizationManager.getSynchronizations();
            TransactionSynchronizationManager.clearSynchronization();
            synchronisations.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        }
    }

    private static void attendre(CountDownLatch fin) {
        try {
            assertThat(fin.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
