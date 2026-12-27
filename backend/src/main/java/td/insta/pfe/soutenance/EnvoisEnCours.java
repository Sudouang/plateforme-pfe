package td.insta.pfe.soutenance;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Les envois de convocations que ce serveur traite en ce moment (US-78). Gardé en mémoire : après un
 * redémarrage, il est vide, et un envoi dont des messages restent « à envoyer » est donc un envoi
 * interrompu, que la reprise peut relancer. Valable pour un seul serveur, comme le verrou de
 * publication.
 */
@Component
class EnvoisEnCours {

    private final Set<Long> ids = ConcurrentHashMap.newKeySet();

    /** @return {@code false} si cet envoi est déjà en cours */
    boolean prendre(Long envoiId) {
        return ids.add(envoiId);
    }

    boolean contient(Long envoiId) {
        return ids.contains(envoiId);
    }

    void retirer(Long envoiId) {
        ids.remove(envoiId);
    }
}
