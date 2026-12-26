package td.insta.pfe.soutenance;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

/**
 * Un seul calcul de planning à la fois pour tout l'INSTA, quel que soit l'algorithme (US-42) : deux
 * calculs en parallèle liraient les mêmes soutenances des autres filières et pourraient donner le
 * même enseignant à la même heure dans deux filières. Le verrou est en mémoire : il suppose une seule
 * instance du backend, ce qui est le cas du déploiement Docker.
 *
 * <p>US-44 : un déplacement manuel prend le même verrou, pour la même raison (il occupe une salle et
 * des jurés que les autres filières lisent), mais il ne dure que quelques millisecondes. Il attend
 * donc brièvement que le verrou se libère au lieu d'être refusé aussitôt, et il n'est pas annoncé
 * comme un calcul : les autres pages n'affichent pas « un calcul est en cours ».
 */
@Component
public class VerrouPlanning {

    /** Attente bornée d'un déplacement, ou d'une génération gênée par un déplacement. */
    static final Duration ATTENTE = Duration.ofSeconds(2);

    /** Le calcul en cours : la filière et son code, pour le message. */
    public record Calcul(Long filiereId, String code) {
    }

    private final Semaphore jeton = new Semaphore(1, true);
    private final AtomicReference<Calcul> enCours = new AtomicReference<>();

    /**
     * Prend le verrou pour une génération ; faux si un autre calcul est en cours. Si c'est seulement
     * un déplacement qui le tient, la génération l'attend au plus {@link #ATTENTE}.
     */
    public boolean prendre(Calcul calcul) {
        boolean pris = jeton.tryAcquire() || (enCours.get() == null && attendre());
        if (pris) {
            enCours.set(calcul);
        }
        return pris;
    }

    /** Rend le verrou d'une génération : à appeler dans un {@code finally}, même si le calcul a échoué. */
    public void rendre(Calcul calcul) {
        if (enCours.compareAndSet(calcul, null)) {
            jeton.release();
        }
    }

    /**
     * Prend le verrou pour un déplacement, en attendant au plus {@link #ATTENTE} ; faux si un calcul
     * ou un autre ajustement le garde plus longtemps. À rendre par {@link #rendreAjustement()}.
     */
    public boolean prendreAjustement() {
        return attendre();
    }

    public void rendreAjustement() {
        jeton.release();
    }

    public Optional<Calcul> enCours() {
        return Optional.ofNullable(enCours.get());
    }

    private boolean attendre() {
        try {
            return jeton.tryAcquire(ATTENTE.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
