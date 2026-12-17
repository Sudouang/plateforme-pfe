package td.insta.pfe.notification;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Les flux SSE ouverts par les navigateurs (US-32) : chaque onglet connecté reçoit aussitôt ses
 * nouvelles notifications et le nombre de non lues. Un flux dure 30 minutes, puis le navigateur
 * se reconnecte avec son jeton du moment ; un commentaire toutes les 25 secondes empêche les
 * intermédiaires (Nginx) de couper une connexion silencieuse.
 */
@Component
public class FluxNotifications {

    static final long DUREE_MS = 30 * 60 * 1000L;

    private final Map<Long, Set<SseEmitter>> abonnes = new ConcurrentHashMap<>();

    public SseEmitter ouvrir(Long utilisateurId, Object compteur) {
        return ouvrir(utilisateurId, compteur, new SseEmitter(DUREE_MS));
    }

    SseEmitter ouvrir(Long utilisateurId, Object compteur, SseEmitter flux) {
        abonnes.computeIfAbsent(utilisateurId, id -> ConcurrentHashMap.newKeySet()).add(flux);
        flux.onCompletion(() -> retirer(utilisateurId, flux));
        flux.onTimeout(flux::complete);
        flux.onError(e -> retirer(utilisateurId, flux));
        envoyer(utilisateurId, flux, SseEmitter.event().name("compteur").data(compteur));
        return flux;
    }

    /** Envoie un événement nommé à tous les onglets ouverts de cet utilisateur. */
    public void pousser(Long utilisateurId, String nom, Object donnees) {
        for (SseEmitter flux : abonnes.getOrDefault(utilisateurId, Set.of())) {
            envoyer(utilisateurId, flux, SseEmitter.event().name(nom).data(donnees));
        }
    }

    @Scheduled(fixedRate = 25_000, initialDelay = 25_000)
    public void entretenir() {
        abonnes.forEach((id, liste) -> liste.forEach(f -> envoyer(id, f, SseEmitter.event().comment("ping"))));
    }

    int ouverts(Long utilisateurId) {
        return abonnes.getOrDefault(utilisateurId, Set.of()).size();
    }

    private void envoyer(Long utilisateurId, SseEmitter flux, SseEmitter.SseEventBuilder evenement) {
        try {
            flux.send(evenement);
        } catch (IOException | RuntimeException e) {
            // Onglet fermé (ou flux en erreur) : Spring a déjà mis fin au flux, il suffit de l'oublier,
            // sans gêner les autres onglets. Le navigateur, s'il est encore ouvert, se reconnectera.
            retirer(utilisateurId, flux);
        }
    }

    private void retirer(Long utilisateurId, SseEmitter flux) {
        abonnes.computeIfPresent(utilisateurId, (id, liste) -> {
            liste.remove(flux);
            return liste.isEmpty() ? null : liste;
        });
    }
}
