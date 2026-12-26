package td.insta.pfe.soutenance;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

/**
 * Un seul calcul de planning à la fois pour tout l'INSTA, quel que soit l'algorithme (US-42) : deux
 * calculs en parallèle liraient les mêmes soutenances des autres filières et pourraient donner le
 * même enseignant à la même heure dans deux filières. Le verrou est en mémoire : il suppose une seule
 * instance du backend, ce qui est le cas du déploiement Docker.
 */
@Component
public class VerrouPlanning {

    /** Le calcul en cours : la filière et son code, pour le message. */
    public record Calcul(Long filiereId, String code) {
    }

    private final AtomicReference<Calcul> enCours = new AtomicReference<>();

    /** Prend le verrou s'il est libre ; faux si un autre calcul est en cours. */
    public boolean prendre(Calcul calcul) {
        return enCours.compareAndSet(null, calcul);
    }

    /** Rend le verrou : à appeler dans un {@code finally}, même si le calcul a échoué. */
    public void rendre(Calcul calcul) {
        enCours.compareAndSet(calcul, null);
    }

    public Optional<Calcul> enCours() {
        return Optional.ofNullable(enCours.get());
    }
}
