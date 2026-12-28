package td.insta.pfe.soutenance;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/**
 * Empêche une période, une disponibilité, une salle ou le sujet d'un groupe de changer pendant
 * qu'un planning se publie (US-45). La publication contrôle ces données puis fige le planning
 * jusqu'à un éventuel retrait (US-79) : une modification validée entre les deux le rendrait faux sans
 * que personne le voie. Le retrait prend aussi le verrou en écriture.
 *
 * <p>Verrou en lecture et en écriture, en mémoire : les modifications prennent la lecture et ne se
 * gênent pas entre elles ; la publication prend l'écriture et attend qu'elles soient validées. Chaque
 * verrou n'est rendu qu'à la fin de la transaction qui l'a pris. Comme {@link VerrouPlanning}, il
 * suppose une seule instance du backend, ce qui est le cas du déploiement Docker. Il ne couvre pas
 * les changements faits par d'autres chemins (compte désactivé, liste des jurés, base modifiée à la
 * main).
 */
@Component
public class VerrouPublication {

    private final ReentrantReadWriteLock verrou = new ReentrantReadWriteLock(true);

    /**
     * À appeler au début d'une transaction qui modifie une donnée lue par la publication : attend au
     * plus {@link VerrouPlanning#ATTENTE} qu'une publication en cours se termine, puis garde le verrou
     * jusqu'à la fin de la transaction.
     */
    public void garderPendantLaTransaction() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Le verrou de publication se prend dans une transaction.");
        }
        ReentrantReadWriteLock.ReadLock lecture = verrou.readLock();
        if (!prendre(() -> lecture.tryLock(VerrouPlanning.ATTENTE.toMillis(), TimeUnit.MILLISECONDS))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Un planning de soutenances est en cours de publication : réessayez dans un instant.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int statut) {
                lecture.unlock();
            }
        });
    }

    /**
     * Exécute la publication sous le verrou en écriture ; {@code publication} doit valider sa propre
     * transaction avant de rendre la main.
     */
    <T> T publier(Supplier<T> publication) {
        if (verrou.getReadHoldCount() > 0) {
            // La transaction en cours a elle-même modifié ces données et garde la lecture jusqu'à sa
            // fin : elle ne peut pas passer à l'écriture. Cela n'arrive que dans les tests, où toute
            // la méthode de test tourne dans une seule transaction.
            return publication.get();
        }
        ReentrantReadWriteLock.WriteLock ecriture = verrou.writeLock();
        if (!prendre(() -> ecriture.tryLock(VerrouPlanning.ATTENTE.toMillis(), TimeUnit.MILLISECONDS))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Une période, des disponibilités ou une salle sont en cours de modification : "
                            + "réessayez dans un instant.");
        }
        try {
            return publication.get();
        } finally {
            ecriture.unlock();
        }
    }

    private interface Essai {
        boolean prendre() throws InterruptedException;
    }

    private static boolean prendre(Essai essai) {
        try {
            return essai.prendre();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
