package td.insta.pfe.notification;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.servlet.http.HttpServletResponse;
import td.insta.pfe.notification.NotificationDtos.Compteur;
import td.insta.pfe.notification.NotificationDtos.MesNotifications;

/** Les notifications de l'utilisateur connecté, quel que soit son rôle (US-32). */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public MesNotifications mesNotifications(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille, @AuthenticationPrincipal Jwt jwt) {
        return service.mesNotifications(utilisateur(jwt), page, taille);
    }

    @GetMapping("/non-lues")
    public Compteur nonLues(@AuthenticationPrincipal Jwt jwt) {
        return service.nonLues(utilisateur(jwt));
    }

    @PutMapping("/{id}/lue")
    public Compteur marquerLue(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.marquerLue(utilisateur(jwt), id);
    }

    @PutMapping("/lues")
    public Compteur toutMarquerLu(@AuthenticationPrincipal Jwt jwt) {
        return service.toutMarquerLu(utilisateur(jwt));
    }

    /** Flux SSE : « compteur » à l'ouverture et à chaque lecture, « notification » à chaque nouvelle. */
    @GetMapping(path = "/flux", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter flux(@AuthenticationPrincipal Jwt jwt, HttpServletResponse reponse) {
        // Nginx ne doit pas retenir les événements dans son tampon.
        reponse.setHeader("X-Accel-Buffering", "no");
        reponse.setHeader("Cache-Control", "no-cache");
        return service.ouvrirFlux(utilisateur(jwt));
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
