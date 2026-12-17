package td.insta.pfe.notification;

import java.time.Instant;
import java.util.List;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationVue(Long id, String titre, String message, String lien, Instant creeLe,
            boolean lue) {

        public static NotificationVue de(Notification n) {
            return new NotificationVue(n.getId(), n.getTitre(), n.getMessage(), n.getLien(), n.getCreeLe(),
                    n.getLueLe() != null);
        }
    }

    /** Une page de notifications, les plus récentes d'abord ; « suivante » s'il en reste d'autres. */
    public record MesNotifications(long nonLues, List<NotificationVue> notifications, boolean suivante) {
    }

    public record Compteur(long nonLues) {
    }

    /** Ce que le flux pousse au navigateur à chaque nouvelle notification. */
    public record Nouvelle(long nonLues, NotificationVue notification) {
    }
}
