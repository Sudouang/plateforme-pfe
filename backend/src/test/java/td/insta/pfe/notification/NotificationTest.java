package td.insta.pfe.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.affectation.EvenementsAffectation.Avis;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEncadrant;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEtudiant;
import td.insta.pfe.affectation.EvenementsAffectation.ProjetConfie;
import td.insta.pfe.binome.BinomeService.InvitationCaduque;
import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
import td.insta.pfe.binome.BinomeService.ReponseInvitation;
import td.insta.pfe.binome.RegleBinomeService.InvitationAnnulee;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.jalon.EvenementsJalons.LigneCalendrier;
import td.insta.pfe.livrable.LivrableDtos.LivrableDepose;
import td.insta.pfe.livrable.LivrableDtos.LivrableRelu;
import td.insta.pfe.livrable.StatutRelecture;
import td.insta.pfe.rappel.EcheanceProche;
import td.insta.pfe.reunion.ReunionDtos.ReunionConsignee;
import td.insta.pfe.reunion.ReunionDtos.TacheAnnoncee;
import td.insta.pfe.sujet.SujetService.SujetDecide;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.VoeuxService.VoeuxModifies;

/**
 * US-32 : chaque événement qui envoie un e-mail laisse aussi une notification, que son
 * destinataire consulte, marque comme lue, et qui est purgée six mois après sa lecture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationTest {

    private static final String ALI = "ali.n@insta.example";
    private static final String HAWA = "hawa.n@insta.example";
    private static final String DEBUT_RAPPEL = "Votre projet « Supervision » n'a encore déposé aucun livrable "
            + "pour ce jalon, ";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private NotificationService service;

    @Autowired
    private ApplicationEventPublisher evenements;

    @Autowired
    private JdbcTemplate jdbc;

    private Utilisateur ali;
    private Utilisateur hawa;

    @BeforeEach
    void preparer() {
        ali = utilisateurs.save(new Utilisateur("Haggar", "Ali", ALI, "x", Role.ETUDIANT));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", HAWA, "x", Role.ENSEIGNANT));
    }

    @Test
    void chaqueEvenementQuiEnvoieUnCourrielLaisseUneNotificationAvecSonLien() throws Exception {
        evenements.publishEvent(new InvitationEnvoyee(ALI, "Ali", "Fatimé Ahmat"));
        evenements.publishEvent(new InvitationAnnulee(ALI, "Ali", "Fatimé Ahmat", "RT", "2026-2027"));
        evenements.publishEvent(new ReponseInvitation(ALI, "Ali", "Fatimé Ahmat", false, "Déjà en binôme."));
        evenements.publishEvent(new InvitationCaduque(ALI, "Ali", "Fatimé Ahmat a formé un autre binôme."));
        evenements.publishEvent(new VoeuxModifies(ALI, "Ali", "Fatimé Ahmat", List.of("Supervision")));
        evenements.publishEvent(new AvisEtudiant(ALI, "Ali", "RT", Avis.PUBLIE, "Supervision", "Hawa Ahmat",
                null, null));
        evenements.publishEvent(new AvisEncadrant(HAWA, "Hawa", "RT", false,
                List.of(new ProjetConfie("Supervision", "Ali Haggar"), new ProjetConfie("Annuaire", "Idriss Abakar"))));
        evenements.publishEvent(new SujetDecide(42L, "Supervision", HAWA, "Hawa", false, "Trop vaste."));
        evenements.publishEvent(new AvisJalons(ALI, "Ali", false, "RT", "2026-2027", true,
                List.of(new LigneCalendrier("Cahier des charges", LocalDate.of(2027, 1, 15), null)), List.of()));
        evenements.publishEvent(new LivrableDepose(HAWA, "Hawa", true, "Ali Haggar", "Supervision",
                "Cahier des charges", 2, "cdc.pdf", true));
        evenements.publishEvent(new LivrableRelu(ALI, "Ali", "Hawa Ahmat", "Supervision", "Cahier des charges",
                2, "cdc.pdf", StatutRelecture.A_REVOIR, "Préciser le périmètre."));
        evenements.publishEvent(new ReunionConsignee(ALI, "Ali", "Hawa Ahmat", "Supervision",
                LocalDate.of(2027, 1, 8), "Revue du cahier des charges.",
                List.of(new TacheAnnoncee("Compléter l'étude", null), new TacheAnnoncee("Maquettes", null))));

        mockMvc.perform(get("/api/notifications").with(role(ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(9))
                .andExpect(jsonPath("$.suivante").value(false))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains(
                        "Réunion du 8 janvier 2027", "Livrable à revoir : Cahier des charges",
                        "Jalons de l'année 2026-2027", "Votre sujet de PFE", "Vœux modifiés par votre binôme",
                        "Invitation retirée", "Invitation déclinée", "Invitation annulée",
                        "Invitation à former un binôme")))
                .andExpect(jsonPath("$.notifications[*].lien").value(contains("/reunions", "/jalons", "/jalons",
                        "/voeux", "/voeux", "/binome", "/binome", "/binome", "/binome")))
                .andExpect(jsonPath("$.notifications[0].message").value(
                        "Hawa Ahmat a consigné la réunion sur votre projet « Supervision ». 2 tâches à mener."))
                .andExpect(jsonPath("$.notifications[1].message").value("Hawa Ahmat demande de revoir la version 2 "
                        + "du livrable « Cahier des charges ». Commentaire : Préciser le périmètre."))
                .andExpect(jsonPath("$.notifications[0].lue").value(false));

        mockMvc.perform(get("/api/notifications").with(role(hawa)))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains(
                        "Livrable déposé : Cahier des charges (en retard)", "Sujet refusé",
                        "Projets de PFE qui vous sont confiés")))
                .andExpect(jsonPath("$.notifications[*].lien").value(contains("/jalons", "/sujets/42", "/jalons")))
                .andExpect(jsonPath("$.notifications[1].message")
                        .value("Votre sujet « Supervision » a été refusé. Motif : Trop vaste."))
                .andExpect(jsonPath("$.notifications[2].message").value(
                        "Vous encadrez ces projets de RT : « Supervision », « Annuaire »."));
    }

    @Test
    void lesAvisDifferentsSelonLeCasOntLeurPropreTitre() throws Exception {
        evenements.publishEvent(new ReponseInvitation(ALI, "Ali", "Fatimé Ahmat", true, null));
        evenements.publishEvent(new ReponseInvitation(ALI, "Ali", "Fatimé Ahmat", false, null));
        for (Avis avis : List.of(Avis.SANS_SUJET, Avis.ATTRIBUE, Avis.CHANGE, Avis.RETIRE)) {
            evenements.publishEvent(new AvisEtudiant(ALI, "Ali", "RT", avis, avis == Avis.SANS_SUJET ? null
                    : "Supervision", "Hawa Ahmat", null, null));
        }
        evenements.publishEvent(new AvisJalons(ALI, "Ali", false, "RT", "2026-2027", false, List.of(), List.of()));
        evenements.publishEvent(new LivrableRelu(ALI, "Ali", "Hawa Ahmat", "Supervision", "Cahier des charges",
                1, "cdc.pdf", StatutRelecture.VALIDE, null));
        evenements.publishEvent(new LivrableDepose(ALI, "Ali", false, "Fatimé Ahmat", "Supervision",
                "Cahier des charges", 1, "cdc.pdf", false));
        evenements.publishEvent(new ReunionConsignee(ALI, "Ali", "Hawa Ahmat", "Supervision",
                LocalDate.of(2027, 1, 8), "Point d'étape.", List.of()));
        evenements.publishEvent(new AvisEncadrant(HAWA, "Hawa", "RT", true,
                List.of(new ProjetConfie("Supervision", "Ali Haggar"))));
        evenements.publishEvent(new SujetDecide(7L, "Annuaire", HAWA, "Hawa", true, null));

        mockMvc.perform(get("/api/notifications").with(role(ali)))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains("Réunion du 8 janvier 2027",
                        "Livrable déposé : Cahier des charges", "Livrable validé : Cahier des charges",
                        "Jalons de l'année 2026-2027 modifiés", "Votre sujet de PFE vous a été retiré",
                        "Votre sujet de PFE a changé", "Un sujet de PFE vous a été attribué",
                        "Pas encore de sujet pour vous", "Invitation déclinée", "Invitation acceptée")))
                .andExpect(jsonPath("$.notifications[0].message").value(
                        "Hawa Ahmat a consigné la réunion sur votre projet « Supervision ». Aucune tâche fixée."))
                .andExpect(jsonPath("$.notifications[1].message").value(
                        "Fatimé Ahmat a déposé le livrable « Cahier des charges » de votre projet."))
                .andExpect(jsonPath("$.notifications[3].message").value(
                        "Le responsable de RT a modifié les jalons de votre PFE (0 jalon)."));
        mockMvc.perform(get("/api/notifications").with(role(hawa)))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains("Sujet validé",
                        "Projet de PFE retiré")))
                .andExpect(jsonPath("$.notifications[1].message").value(
                        "Le responsable de RT a retiré « Supervision » des projets que vous encadrez."));
    }

    @Test
    void unRappelDEcheanceLaisseUneNotification() throws Exception {
        evenements.publishEvent(new EcheanceProche(ALI, "Ali", "Supervision", "Cahier des charges",
                LocalDate.of(2027, 1, 15), 3));
        evenements.publishEvent(new EcheanceProche(ALI, "Ali", "Supervision", "Conception",
                LocalDate.of(2027, 1, 13), 1));
        mockMvc.perform(get("/api/notifications").with(role(ali)))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains(
                        "Échéance le 13 janvier 2027 : Conception", "Échéance le 15 janvier 2027 : Cahier des charges")))
                .andExpect(jsonPath("$.notifications[*].message").value(contains(
                        DEBUT_RAPPEL + "attendu demain.", DEBUT_RAPPEL + "attendu dans 3 jours.")))
                .andExpect(jsonPath("$.notifications[0].lien").value("/jalons"));
    }

    @Test
    void sansCompteActifPasDeNotification() {
        ali.desactiver();
        evenements.publishEvent(new InvitationEnvoyee(ALI, "Ali", "Fatimé Ahmat"));
        evenements.publishEvent(new InvitationEnvoyee("inconnu@insta.example", "Moussa", "Fatimé Ahmat"));
        assertThat(notifications.count()).isZero();
    }

    @Test
    void lireUneNotificationLaMarqueLueEtNeConcerneQueSonDestinataire() throws Exception {
        Notification n = notifications.save(new Notification(ali, "Titre", "Message", "/jalons"));
        notifications.save(new Notification(ali, "Autre", "Message", "/voeux"));

        mockMvc.perform(put("/api/notifications/{id}/lue", n.getId()).with(role(hawa)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Notification introuvable."));
        mockMvc.perform(put("/api/notifications/{id}/lue", n.getId()).with(role(ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(1));
        // Lire deux fois ne change rien.
        mockMvc.perform(put("/api/notifications/{id}/lue", n.getId()).with(role(ali)))
                .andExpect(jsonPath("$.nonLues").value(1));
        mockMvc.perform(get("/api/notifications/non-lues").with(role(ali)))
                .andExpect(jsonPath("$.nonLues").value(1));

        mockMvc.perform(put("/api/notifications/lues").with(role(ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(0));
        mockMvc.perform(get("/api/notifications").with(role(ali)))
                .andExpect(jsonPath("$.notifications[*].lue").value(contains(true, true)));
        // Rien à marquer : la réponse reste la même.
        mockMvc.perform(put("/api/notifications/lues").with(role(ali))).andExpect(jsonPath("$.nonLues").value(0));
        mockMvc.perform(get("/api/notifications/non-lues").with(role(hawa))).andExpect(jsonPath("$.nonLues").value(0));
    }

    @Test
    void lesNotificationsSeLisentParPages() throws Exception {
        for (int i = 1; i <= 3; i++) {
            notifications.save(new Notification(ali, "Avis " + i, "Message", "/jalons"));
        }
        mockMvc.perform(get("/api/notifications").param("taille", "2").with(role(ali)))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains("Avis 3", "Avis 2")))
                .andExpect(jsonPath("$.suivante").value(true))
                .andExpect(jsonPath("$.nonLues").value(3));
        mockMvc.perform(get("/api/notifications").param("page", "1").param("taille", "2").with(role(ali)))
                .andExpect(jsonPath("$.notifications[*].titre").value(contains("Avis 1")))
                .andExpect(jsonPath("$.suivante").value(false));
        // Taille et page bornées.
        mockMvc.perform(get("/api/notifications").param("page", "-1").param("taille", "0").with(role(ali)))
                .andExpect(jsonPath("$.notifications", hasSize(1)));
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void unTexteTropLongEstTronque() {
        String titre = "T".repeat(200);
        Notification n = new Notification(ali, "  " + titre + "  ", "M".repeat(600), "/jalons");
        assertThat(n.getTitre()).hasSize(Notification.TITRE_MAX).endsWith("T…");
        assertThat(n.getMessage()).hasSize(Notification.MESSAGE_MAX).endsWith("M…");
        assertThat(new Notification(ali, " Court ", "Message", "/jalons").getTitre()).isEqualTo("Court");
    }

    @Test
    void lesNotificationsLuesDepuisPlusDeSixMoisSontPurgees() {
        Notification ancienne = notifications.save(new Notification(ali, "Ancienne", "Lue il y a 7 mois", "/jalons"));
        Notification recente = notifications.save(new Notification(ali, "Récente", "Lue il y a 5 mois", "/jalons"));
        Notification nonLue = notifications.save(new Notification(ali, "Non lue", "Jamais lue", "/jalons"));
        notifications.flush();
        Instant maintenant = Instant.now();
        lueLe(ancienne, maintenant.minus(213, ChronoUnit.DAYS));
        lueLe(recente, maintenant.minus(150, ChronoUnit.DAYS));
        jdbc.update("update notification set cree_le = ? where id = ?",
                Timestamp.from(maintenant.minus(400, ChronoUnit.DAYS)), nonLue.getId());

        assertThat(service.purger()).isEqualTo(1);
        assertThat(service.purger()).isZero();
        assertThat(jdbc.queryForList("select titre from notification order by id", String.class))
                .containsExactly("Récente", "Non lue");
    }

    @Test
    void leFluxSOuvreSansTamponPourLUtilisateurConnecte() throws Exception {
        mockMvc.perform(get("/api/notifications/flux").with(role(ali)))
                .andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no"));
        mockMvc.perform(get("/api/notifications/flux")).andExpect(status().isUnauthorized());
    }

    private void lueLe(Notification n, Instant quand) {
        jdbc.update("update notification set lue_le = ? where id = ?", Timestamp.from(quand), n.getId());
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
