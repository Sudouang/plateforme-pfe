package td.insta.pfe.notification;

import java.time.Instant;
import java.time.ZonedDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.notification.NotificationDtos.Compteur;
import td.insta.pfe.notification.NotificationDtos.MesNotifications;
import td.insta.pfe.notification.NotificationDtos.NotificationVue;
import td.insta.pfe.notification.NotificationDtos.Nouvelle;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Notifications dans l'application (US-32). Elles sont enregistrées dans la transaction de
 * l'événement qui les cause, puis poussées aux navigateurs ouverts une fois celle-ci validée.
 * Les notifications lues depuis plus de six mois sont purgées chaque nuit ; les non lues restent.
 */
@Service
@Transactional
public class NotificationService {

    static final int TAILLE_MAX = 50;
    static final int MOIS_CONSERVATION = 6;

    private static final Logger LOG = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final UtilisateurRepository utilisateurs;
    private final FluxNotifications flux;

    public NotificationService(NotificationRepository notifications, UtilisateurRepository utilisateurs,
            FluxNotifications flux) {
        this.notifications = notifications;
        this.utilisateurs = utilisateurs;
        this.flux = flux;
    }

    /** Notifie le titulaire de cette adresse, s'il a un compte actif ; sinon ne fait rien. */
    public void notifier(String email, String titre, String message, String lien) {
        utilisateurs.findByEmail(email).filter(u -> u.isActif()).ifPresent(u -> {
            Notification n = notifications.save(new Notification(u, titre, message, lien));
            NotificationVue vue = NotificationVue.de(n);
            Long id = u.getId();
            apresValidation(() -> flux.pousser(id, "notification", new Nouvelle(nonLues(id).nonLues(), vue)));
        });
    }

    @Transactional(readOnly = true)
    public MesNotifications mesNotifications(Long utilisateurId, int page, int taille) {
        int t = Math.clamp(taille, 1, TAILLE_MAX);
        Page<Notification> resultat = notifications.findByDestinataireIdOrderByCreeLeDescIdDesc(utilisateurId,
                PageRequest.of(Math.max(page, 0), t));
        return new MesNotifications(notifications.countByDestinataireIdAndLueLeIsNull(utilisateurId),
                resultat.map(NotificationVue::de).getContent(), resultat.hasNext());
    }

    @Transactional(readOnly = true)
    public Compteur nonLues(Long utilisateurId) {
        return new Compteur(notifications.countByDestinataireIdAndLueLeIsNull(utilisateurId));
    }

    public Compteur marquerLue(Long utilisateurId, Long notificationId) {
        Notification n = notifications.findByIdAndDestinataireId(notificationId, utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable."));
        if (n.marquerLue()) {
            notifications.flush();
            prevenirAutresOnglets(utilisateurId);
        }
        return nonLues(utilisateurId);
    }

    public Compteur toutMarquerLu(Long utilisateurId) {
        if (notifications.toutMarquerLu(utilisateurId, Instant.now()) > 0) {
            prevenirAutresOnglets(utilisateurId);
        }
        return new Compteur(0);
    }

    @Transactional(readOnly = true)
    public SseEmitter ouvrirFlux(Long utilisateurId) {
        return flux.ouvrir(utilisateurId, nonLues(utilisateurId));
    }

    /** Chaque nuit à 3 h 30, heure de N'Djamena. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Africa/Ndjamena")
    public int purger() {
        Instant limite = ZonedDateTime.now(Fuseau.TCHAD).minusMonths(MOIS_CONSERVATION).toInstant();
        int n = notifications.purgerLuesAvant(limite);
        if (n > 0) {
            LOG.info("{} notifications lues depuis plus de {} mois supprimées.", n, MOIS_CONSERVATION);
        }
        return n;
    }

    /** Le compteur des autres onglets ouverts suit la lecture faite dans celui-ci. */
    private void prevenirAutresOnglets(Long utilisateurId) {
        apresValidation(() -> flux.pousser(utilisateurId, "compteur", nonLues(utilisateurId)));
    }

    /**
     * Prévenir les onglets est un plus : un échec ne doit jamais faire échouer l'action qui a
     * créé ou lu la notification, déjà validée.
     */
    private static void apresValidation(Runnable action) {
        Runnable prudente = () -> {
            try {
                action.run();
            } catch (RuntimeException e) {
                LOG.warn("Notification non poussée aux onglets ouverts : {}", e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    prudente.run();
                }
            });
        } else {
            prudente.run();
        }
    }
}
