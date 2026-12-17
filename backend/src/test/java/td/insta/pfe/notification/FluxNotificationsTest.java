package td.insta.pfe.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import td.insta.pfe.notification.NotificationDtos.Compteur;
import td.insta.pfe.notification.NotificationDtos.Nouvelle;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-32 : les onglets ouverts reçoivent leurs notifications par le flux SSE, une fois seulement
 * la transaction qui les crée validée ; un onglet fermé est retiré du flux.
 */
@SpringBootTest
class FluxNotificationsTest {

    private static final String EMAIL = "flux.n@insta.example";

    @Autowired
    private FluxNotifications flux;

    @Autowired
    private NotificationService service;

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private TransactionTemplate transaction;

    private Utilisateur ali;

    @BeforeEach
    void preparer() {
        ali = utilisateurs.save(new Utilisateur("Haggar", "Ali", EMAIL, "x", Role.ETUDIANT));
    }

    @AfterEach
    void nettoyer() {
        transaction.executeWithoutResult(t -> {
            notifications.deleteAll(notifications.findByDestinataireIdOrderByCreeLeDescIdDesc(ali.getId(),
                    Pageable.unpaged()).getContent());
            utilisateurs.deleteById(ali.getId());
        });
    }

    @Test
    void laNotificationPartAuxOngletsApresLaValidationDeLaTransaction() {
        Onglet onglet = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), onglet);
        Onglet second = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), second);
        assertThat(flux.ouverts(ali.getId())).isEqualTo(2);

        transaction.executeWithoutResult(t -> {
            service.notifier(EMAIL, "Sujet validé", "Votre sujet a été validé.", "/sujets/1");
            assertThat(onglet.recus).hasSize(1);
        });
        assertThat(onglet.recus).hasSize(2);
        assertThat(onglet.recus.get(1)).isInstanceOfSatisfying(Nouvelle.class, n -> {
            assertThat(n.nonLues()).isEqualTo(1);
            assertThat(n.notification().titre()).isEqualTo("Sujet validé");
            assertThat(n.notification().lien()).isEqualTo("/sujets/1");
        });
        assertThat(second.recus).hasSize(2);

        // Une lecture met à jour le compteur des autres onglets.
        Long id = ((Nouvelle) onglet.recus.get(1)).notification().id();
        service.marquerLue(ali.getId(), id);
        assertThat(second.recus.get(2)).isEqualTo(new Compteur(0));
        service.notifier(EMAIL, "Réunion", "Message", "/reunions");
        service.toutMarquerLu(ali.getId());
        assertThat(second.recus).hasSize(5);
        assertThat(second.recus.get(4)).isEqualTo(new Compteur(0));
    }

    @Test
    void unOngletFermeEstRetireDuFlux() {
        Onglet ouvert = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), ouvert);
        Onglet ferme = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), ferme);
        ferme.ferme = true;

        flux.entretenir();
        assertThat(flux.ouverts(ali.getId())).isEqualTo(1);
        assertThat(ouvert.recus).containsExactly(new Compteur(0), "ping");

        ouvert.complete();
        assertThat(flux.ouverts(ali.getId())).isZero();
        flux.pousser(ali.getId(), "compteur", new Compteur(0));
    }

    @Test
    void unOngletDejaFermeALOuvertureNEstPasGarde() {
        Onglet ferme = new Onglet();
        ferme.ferme = true;
        flux.ouvrir(ali.getId(), new Compteur(0), ferme);
        assertThat(flux.ouverts(ali.getId())).isZero();
    }

    @Test
    void unOngletFermeNeFaitPasEchouerLaLectureDansUnAutre() {
        Onglet ferme = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), ferme);
        ferme.ferme = true;
        Onglet enPanne = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), enPanne);
        enPanne.panne = true;
        Long id = transaction.execute(t -> notifications.save(new Notification(utilisateurs.findById(ali.getId())
                .orElseThrow(), "Sujet refusé", "Message", "/sujets/1")).getId());

        Onglet ouvert = new Onglet();
        flux.ouvrir(ali.getId(), new Compteur(0), ouvert);

        assertThat(service.marquerLue(ali.getId(), id)).isEqualTo(new Compteur(0));
        assertThat(flux.ouverts(ali.getId())).isEqualTo(1);
        assertThat(ouvert.recus).containsExactly(new Compteur(0), new Compteur(0));
    }

    /** Un onglet de navigateur simulé, qui garde ce qu'il reçoit. */
    private static final class Onglet extends SseEmitter {

        private final List<Object> recus = new ArrayList<>();
        private boolean ferme;
        private boolean panne;
        private final List<Runnable> fermetures = new ArrayList<>();

        @Override
        public void send(SseEventBuilder evenement) throws IOException {
            if (ferme) {
                throw new IOException("Onglet fermé");
            }
            if (panne) {
                throw new UnsupportedOperationException("Panne imprévue");
            }
            // Les données arrivent sans type de média ; le texte du protocole (event:, data:, :ping) en a un.
            for (var partie : evenement.build()) {
                Object donnee = partie.getData();
                if (partie.getMediaType() == null) {
                    recus.add(donnee);
                } else if (donnee instanceof String texte && texte.startsWith(":")) {
                    recus.add("ping");
                }
            }
        }

        @Override
        public synchronized void onCompletion(Runnable action) {
            fermetures.add(action);
        }

        @Override
        public synchronized void complete() {
            fermetures.forEach(Runnable::run);
        }

        /** Comme Spring une fois l'erreur d'écriture constatée : on ne peut plus rien faire du flux. */
        @Override
        public synchronized void completeWithError(Throwable e) {
            throw new IllegalStateException("Flux déjà en erreur");
        }
    }
}
