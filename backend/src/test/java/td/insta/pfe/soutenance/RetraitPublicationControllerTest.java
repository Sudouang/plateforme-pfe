package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-79 : retrait de la publication d'un planning (H-28). L'horloge est un double : chaque test fixe
 * l'heure par rapport à la première soutenance, le lundi à 8 h 00 (heure de N'Djamena). Le serveur
 * de messagerie est simulé, comme pour l'US-78.
 *
 * <p>Le scénario, en RT, salle A : « Annuaire LDAP » à 8 h 00, binôme d'Abdel et Fatimé, jury
 * Kaltouma (présidente), Mariam (rapporteure), Idriss (encadrant) ; « Supervision réseau » à 9 h 00,
 * projet de Moussa encadré par Nour, encadrante externe invitée, jury Kaltouma, Ali et Yaya ;
 * « Capteurs », de Hawa, n'est pas placé.
 *
 * <p>Ces tests tournent dans la transaction du test : le fil des convocations n'est pas lancé, et
 * chaque test appelle lui-même {@link ExpediteurConvocations#traiter}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class RetraitPublicationControllerTest {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final String MOTIF = "Membre du jury indisponible ce jour-là";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private ExpediteurConvocations expediteur;

    @Autowired
    private EnvoisEnCours enCours;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @MockitoBean
    private JavaMailSender serveur;

    @MockitoBean
    private Clock horloge;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur nour;
    private Utilisateur ali;
    private Utilisateur abdel;
    private Utilisateur hawa;
    private Filiere rt;
    private Departement gi;
    private AnneeUniversitaire annee;
    private LocalDate lundi;
    private Instant premiere;

    @BeforeEach
    void preparer() {
        responsable = connecte(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x", Role.RESPONSABLE));
        admin = connecte(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x", Role.ADMINISTRATEUR));
        kaltouma = enseignant("Djibrine", "Kaltouma");
        mariam = enseignant("Moussa", "Mariam");
        idriss = enseignant("Saleh", "Idriss");
        ali = enseignant("Mahamat", "Ali");
        nour = connecte(new Utilisateur("Hissein", "Nour", "n.hissein@entreprise.example", "x",
                Role.ENCADRANT_EXTERNE));
        abdel = etudiant("Mahamat", "Abdel");
        hawa = etudiant("Ahmat", "Hawa");
        gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        premiere = lundi.atTime(8, 0).atZone(Fuseau.TCHAD).toInstant();
        heure(premiere.minusSeconds(3600));
    }

    /** US-54 : la reprise termine un envoi commencé, elle reste possible tant que l'année n'est pas archivée. */
    @Test
    void laRepriseDeLAvisResteOuverteHorsDeLAnneeActive() throws Exception {
        long planning = scenario(true);
        envoyerEtTraiter(planning);
        Mockito.reset(serveur);
        doThrow(new MailSendException("Délai dépassé")).when(serveur).send(any(SimpleMailMessage.class));
        retirer(responsable, planning, MOTIF).andExpect(status().isOk());
        traiter(planning, NatureEnvoi.RETRAIT);
        long retrait = jdbc.queryForObject("select id from retrait_publication", Long.class);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);

        reprendre(responsable, retrait).andExpect(status().is2xxSuccessful());
        em.flush();
    }

    @Test
    void lAvisDeRetraitDUneAnneeArchiveeNeSeReprendPlus() throws Exception {
        long planning = scenario(true);
        envoyerEtTraiter(planning);
        Mockito.reset(serveur);
        doThrow(new MailSendException("Délai dépassé")).when(serveur).send(any(SimpleMailMessage.class));
        retirer(responsable, planning, MOTIF).andExpect(status().isOk());
        traiter(planning, NatureEnvoi.RETRAIT);
        long retrait = jdbc.queryForObject("select id from retrait_publication", Long.class);
        AnneesArchivees.archiver(em, jdbc, annee, admin);

        // Hibernate écrit à la validation : elle échoue, donc aucun message ne part.
        reprendre(responsable, retrait);
        assertThatThrownBy(em::flush).hasStackTraceContaining(AnneesArchivees.REFUS);
    }

    @Test
    void leRetraitRemetAuBrouillonEtPrevientUneSeuleFoisChaquePersonneNotifiee(CapturedOutput journal)
            throws Exception {
        long planning = scenario(true);
        doThrow(new MailSendException("Délai dépassé")).when(serveur)
                .send(argThat((SimpleMailMessage m) -> m.getTo()[0].equals(mariam.getEmail())));
        envoyerEtTraiter(planning);
        // Ali est désactivé après sa convocation : il n'est pas prévenu.
        jdbc.update("update utilisateur set actif = false where id = ?", ali.getId());
        em.clear();
        Mockito.reset(serveur);

        apercu(responsable, planning).andExpect(status().isOk())
                .andExpect(jsonPath("$.refus").doesNotExist())
                .andExpect(jsonPath("$.aPrevenir").value(8))
                .andExpect(jsonPath("$.nonPrevenus", contains("Ali Mahamat")))
                .andExpect(jsonPath("$.convocationsEnvoyees").value(true));

        retirer(responsable, planning, "  " + MOTIF + "  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.publication").doesNotExist())
                .andExpect(jsonPath("$.planning.retraits").value(1))
                .andExpect(jsonPath("$.planning.soutenances.length()").value(2));
        assertThat(jdbc.queryForList("select distinct statut from soutenance where planning_id = ?", String.class,
                planning)).containsExactly("BROUILLON");
        assertThat(jdbc.queryForObject("select count(*) from soutenance_non_placee where planning_id = ?", Long.class,
                planning)).isEqualTo(1);
        Map<String, Object> retrait = jdbc.queryForMap("select * from retrait_publication");
        assertThat(retrait).containsEntry("motif", MOTIF).containsEntry("planning_id", planning)
                .containsEntry("publie_par_id", responsable.getId()).containsEntry("retire_par_id", responsable.getId());

        // Une notification d'annulation par personne prévenue ; ni Hawa (non placée) ni Ali (désactivé).
        assertThat(notifications(kaltouma)).containsExactly("Convocation à un jury de soutenance", "Convocation annulée");
        assertThat(notifications(nour)).containsExactly("Invitation à une soutenance", "Invitation annulée");
        assertThat(notifications(hawa)).containsExactly("Soutenance pas encore planifiée");
        assertThat(notifications(ali)).containsExactly("Convocation à un jury de soutenance");
        assertThat(jdbc.queryForList("select message from notification where titre like '%annulée'", String.class))
                .hasSize(8).allSatisfy(m -> assertThat(m).doesNotContain("indisponible", "@"));

        traiter(planning, NatureEnvoi.RETRAIT);
        Map<String, SimpleMailMessage> messages = envoyes(8);
        SimpleMailMessage presidente = messages.get(kaltouma.getEmail());
        assertThat(presidente.getSubject()).isEqualTo("Convocation annulée : soutenances de PFE (RT) – Plateforme PFE INSTA");
        assertThat(presidente.getText()).contains("Le planning des soutenances de PFE de la filière RT (Réseaux et "
                + "télécommunications), publié le ", ", a été retiré pour être corrigé.",
                "La convocation que vous avez reçue n'est plus valable. Si vous êtes toujours concerné(e) après la "
                        + "correction, vous recevrez une nouvelle convocation.",
                "Pour toute question, contactez Brahim Oumar, responsable de la filière RT.");
        // Mariam n'a peut-être vu que la notification : l'e-mail de sa convocation avait échoué.
        assertThat(messages.get(mariam.getEmail()).getText()).contains("La convocation qui vous a été adressée, par "
                + "e-mail ou dans la plateforme, n'est plus valable.");
        SimpleMailMessage externe = messages.get(nour.getEmail());
        assertThat(externe.getSubject()).startsWith("Invitation annulée : soutenances de PFE (RT)");
        assertThat(externe.getText()).contains("L'invitation que vous avez reçue n'est plus valable.",
                "vous recevrez une nouvelle invitation.");
        assertThat(messages).doesNotContainKeys(hawa.getEmail(), ali.getEmail());
        messages.values().forEach(m -> assertThat(m.getText()).doesNotContain("indisponible", "@", "jury"));

        historique(admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.retraits.length()").value(1))
                .andExpect(jsonPath("$.retraits[0].motif").value(MOTIF))
                .andExpect(jsonPath("$.retraits[0].publiePar").value("Brahim Oumar"))
                .andExpect(jsonPath("$.retraits[0].retirePar").value("Brahim Oumar"))
                .andExpect(jsonPath("$.retraits[0].avis.acceptees").value(8))
                .andExpect(jsonPath("$.retraits[0].avis.nonPrevenus").value(1))
                .andExpect(jsonPath("$.retraits[0].avis.nomsNonPrevenus", contains("Ali Mahamat")))
                .andExpect(jsonPath("$.retraits[0].avis.reprisePossible").value(false));
        assertThat(journal.getAll()).contains("Publication du planning " + planning + " retirée : 8 avis de retrait")
                .doesNotContain(MOTIF);
        historique(abdel).andExpect(status().isForbidden());
        Utilisateur autre = connecte(new Utilisateur("Issa", "Zara", "z.issa@insta.example", "x", Role.RESPONSABLE));
        filieres.save(new Filiere("GC", "Génie civil", Niveau.LICENCE, gi, autre));
        historique(autre).andExpect(status().isNotFound());
    }

    @Test
    void sansResponsableActifLAvisRenvoieVersLAdministration() throws Exception {
        long planning = scenario(true);
        envoyerEtTraiter(planning);
        jdbc.update("update utilisateur set actif = false where id = ?", responsable.getId());
        em.clear();
        Mockito.reset(serveur);

        retirer(admin, planning, MOTIF).andExpect(status().isOk());
        traiter(planning, NatureEnvoi.RETRAIT);
        Map<String, SimpleMailMessage> messages = envoyes(9);
        assertThat(messages.get(abdel.getEmail()).getText()).contains("Pour toute question, contactez l'administration "
                + "de l'INSTA : la filière RT n'a pas de responsable désigné.").doesNotContain("Brahim");
        historique(admin).andExpect(jsonPath("$.retraits[0].retirePar").value("Fictif Admin"))
                .andExpect(jsonPath("$.retraits[0].publiePar").value("Brahim Oumar"));
    }

    @Test
    void leRetraitEstRefuseDesLeDebutDeLaPremiereSoutenance() throws Exception {
        long planning = scenario(true);
        String commence = "La première soutenance de RT a commencé le " + JOUR.format(lundi) + " à 8 h 00 : la "
                + "publication ne se retire plus.";

        heure(premiere);
        apercu(responsable, planning).andExpect(jsonPath("$.refus").value(commence));
        retirer(responsable, planning, MOTIF).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(commence));
        heure(premiere.plusSeconds(1));
        retirer(admin, planning, MOTIF).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(commence));

        heure(premiere.minusMillis(1));
        apercu(responsable, planning).andExpect(jsonPath("$.refus").doesNotExist())
                .andExpect(jsonPath("$.aPrevenir").value(0))
                .andExpect(jsonPath("$.convocationsEnvoyees").value(false));
        retirer(responsable, planning, MOTIF).andExpect(status().isOk());
        // Aucune convocation n'était partie : personne à prévenir, aucun envoi.
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations", Long.class)).isZero();
        historique(responsable).andExpect(jsonPath("$.retraits[0].avis").doesNotExist());
    }

    @Test
    void leMotifLaVersionLAnneeLaFiliereEtLAccesSontControles() throws Exception {
        long planning = scenario(false);
        retirer(responsable, planning, MOTIF).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Le planning de RT n'est pas publié : il n'y a aucune publication à retirer : la page va se "
                        + "recharger."));
        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ? where id = ?",
                responsable.getId(), planning);
        jdbc.update("update soutenance set statut = 'PLANIFIEE' where planning_id = ?", planning);
        em.clear();

        retirer(responsable, planning, "Malade").andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail")
                .value("Le motif du retrait doit compter de 10 à 500 caractères (il en compte 6)."));
        retirer(responsable, planning, null).andExpect(status().isBadRequest());
        retirer(responsable, planning, "x".repeat(501)).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/plannings/" + planning + "/retrait").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + (version(planning) - 1) + ",\"motif\":\"" + MOTIF + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(startsWith("Le planning de RT a changé depuis votre affichage")));
        retirer(abdel, planning, MOTIF).andExpect(status().isForbidden());
        Utilisateur autre = connecte(new Utilisateur("Issa", "Zara", "z.issa@insta.example", "x", Role.RESPONSABLE));
        filieres.save(new Filiere("GC", "Génie civil", Niveau.LICENCE, gi, autre));
        retirer(autre, planning, MOTIF).andExpect(status().isNotFound());

        // Filière désactivée : hors de tout périmètre, même pour l'administrateur ; il faut la réactiver.
        jdbc.update("update filiere set actif = false where id = ?", rt.getId());
        em.clear();
        retirer(admin, planning, MOTIF).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Filière introuvable."));
        jdbc.update("update filiere set actif = true where id = ?", rt.getId());

        // L'année n'est plus active : refusé explicitement.
        jdbc.update("update annee_universitaire set active = null where id = ?", annee.getId());
        em.clear();
        retirer(admin, planning, MOTIF).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Le planning de RT appartient à l'année " + annee.getLibelle() + ", qui n'est plus l'année active : "
                        + "sa publication ne se retire plus."));
        jdbc.update("update annee_universitaire set active = true where id = ?", annee.getId());
        em.clear();

        retirer(admin, planning, MOTIF).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from retrait_publication", Long.class)).isEqualTo(1);
    }

    @Test
    void lAvisSeRepriseApresUnChangementDuJuryEtUneNouvelleGenerationMaisPlusApresUneNouvellePublication()
            throws Exception {
        long planning = scenario(true);
        envoyerEtTraiter(planning);
        Mockito.reset(serveur);
        doThrow(new MailSendException("Délai dépassé")).when(serveur)
                .send(argThat((SimpleMailMessage m) -> m.getTo()[0].equals(mariam.getEmail())));
        retirer(responsable, planning, MOTIF).andExpect(status().isOk());
        traiter(planning, NatureEnvoi.RETRAIT);
        long retrait = jdbc.queryForObject("select id from retrait_publication", Long.class);
        long avis = envoi(NatureEnvoi.RETRAIT);
        historique(responsable).andExpect(jsonPath("$.retraits[0].avis.echecs").value(1))
                .andExpect(jsonPath("$.retraits[0].avis.reprisePossible").value(true));

        // Mariam sort du jury, puis une nouvelle génération supprime le planning : l'avis garde ses lignes.
        Utilisateur yaya = utilisateurs.findByEmail("yaya.djibrine@insta.example").orElseThrow();
        jdbc.update("update membre_jury set utilisateur_id = ? where utilisateur_id = ?", yaya.getId(), mariam.getId());
        supprimerPlanning(planning);
        historique(responsable).andExpect(jsonPath("$.retraits[0].avis.echecs").value(1));
        assertThat(jdbc.queryForObject("select planning_id from retrait_publication", Long.class)).isNull();

        Mockito.reset(serveur);
        reprendre(responsable, retrait).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.retraits[0].avis.aEnvoyer").value(1))
                .andExpect(jsonPath("$.retraits[0].avis.enCours").value(true));
        reprendre(admin, retrait).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value(startsWith("L'envoi de l'avis de retrait est encore en cours")));
        traiterEnvoi(avis);
        assertThat(envoyes(1)).containsOnlyKeys(mariam.getEmail());
        assertThat(notifications(mariam)).containsExactly("Convocation à un jury de soutenance", "Convocation annulée");
        reprendre(responsable, retrait).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(startsWith("Aucun avis à reprendre")));

        // Une nouvelle publication existe : l'avis ne se reprend plus, même s'il reste un échec.
        jdbc.update("update convocation set statut = 'ECHEC' where envoi_id = ? and destinataire_id = ?", avis,
                mariam.getId());
        Planning nouveau = new Planning(rt, annees.getReferenceById(annee.getId()), Algorithme.GLOUTON, 0,
                utilisateurs.getReferenceById(responsable.getId()));
        nouveau.publier(utilisateurs.getReferenceById(responsable.getId()));
        em.persist(nouveau);
        em.flush();
        em.clear();
        String sansReprise = "Le planning de RT a été publié à nouveau depuis : l'avis de retrait ne se reprend plus, "
                + "pour ne pas annoncer une annulation à une personne peut-être déjà reconvoquée.";
        historique(responsable).andExpect(jsonPath("$.retraits[0].avis.reprisePossible").value(false))
                .andExpect(jsonPath("$.retraits[0].avis.sansReprise").value(sansReprise));
        reprendre(responsable, retrait).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(sansReprise));
    }

    @Test
    void laNouvellePublicationConvoqueTousEtSeulsLesAnciensConvoquesLisentQuElleRemplaceLaPremiere()
            throws Exception {
        long planning = scenario(true);
        envoyerEtTraiter(planning);
        retirer(responsable, planning, MOTIF).andExpect(status().isOk());
        traiter(planning, NatureEnvoi.RETRAIT);
        Mockito.reset(serveur);

        // Mariam, rapporteure malade, est remplacée par Zara, qui ne siégeait nulle part ; puis on republie.
        Utilisateur zara = enseignant("Issa", "Zara");
        jdbc.update("update membre_jury set utilisateur_id = ? where utilisateur_id = ?", zara.getId(), mariam.getId());
        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ? where id = ?",
                responsable.getId(), planning);
        jdbc.update("update soutenance set statut = 'PLANIFIEE' where planning_id = ?", planning);
        em.clear();
        envoyerEtTraiter(planning);

        Map<String, SimpleMailMessage> messages = envoyes(10);
        assertThat(messages).containsKey(zara.getEmail()).doesNotContainKey(mariam.getEmail());
        String remplace = "Cette convocation remplace celle du ";
        assertThat(messages.get(zara.getEmail()).getText()).doesNotContain("remplace celle");
        assertThat(messages.get(kaltouma.getEmail()).getText()).contains(remplace, ", qui n'est plus valable.");
        assertThat(messages.get(abdel.getEmail()).getText()).contains(remplace);
        assertThat(messages.get(nour.getEmail()).getText()).contains("Cette invitation remplace celle du ");
        assertThat(messages.get(hawa.getEmail()).getText()).doesNotContain("remplace celle");
        // Mariam a reçu l'avis de retrait, mais aucune nouvelle convocation.
        assertThat(notifications(mariam)).containsExactly("Convocation à un jury de soutenance", "Convocation annulée");
    }

    @Test
    void pendantUnEnvoiLeRetraitLaGenerationEtLaPublicationAttendent() throws Exception {
        long planning = scenario(true);
        envoyer(responsable, planning).andExpect(status().isAccepted());
        String envoiEnCours = "L'envoi des convocations de RT est en cours : attendez qu'il se termine pour retirer la "
                + "publication.";
        apercu(responsable, planning).andExpect(jsonPath("$.refus").value(envoiEnCours));
        retirer(responsable, planning, MOTIF).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(envoiEnCours));
        traiter(planning, NatureEnvoi.CONVOCATION);

        Mockito.reset(serveur);
        retirer(responsable, planning, MOTIF).andExpect(status().isOk());
        String avis = "L'avis de retrait de la publication de RT est en cours d'envoi : attendez qu'il se termine ";
        mockMvc.perform(post("/api/plannings/generer").with(role(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + rt.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":true}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(avis + "pour générer à nouveau."));
        long capteurs = jdbc.queryForObject("select projet_id from soutenance_non_placee where planning_id = ?",
                Long.class, planning);
        mockMvc.perform(post("/api/plannings/" + planning + "/publication").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(planning) + ",\"nonPlaceesConfirmees\":[" + capteurs + "]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(avis + "pour publier à nouveau."));

        // Un avis en échec ne bloque pas la nouvelle publication, mais le dialogue le signale.
        doThrow(new MailSendException("Délai dépassé")).when(serveur)
                .send(argThat((SimpleMailMessage m) -> m.getTo()[0].equals(mariam.getEmail())));
        traiter(planning, NatureEnvoi.RETRAIT);
        mockMvc.perform(get("/api/plannings/" + planning + "/publication").with(role(responsable)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.avertissements", hasItem(startsWith(
                        "1 avis de retrait n'a pas été accepté par le serveur de messagerie (échec ou envoi "
                                + "interrompu). Après cette publication, ils ne se reprendront plus"))));
    }

    // --- Outils ---

    /** Le scénario décrit en tête de classe ; renvoie l'identifiant du planning de RT. */
    private long scenario(boolean publier) {
        Utilisateur yaya = enseignant("Djibrine", "Yaya");
        Utilisateur fatime = etudiant("Ali", "Fatimé");
        Utilisateur moussa = etudiant("Adoum", "Moussa");
        Projet ldap = projet(idriss, "Annuaire LDAP", GroupesEssai.binome(annee, rt, abdel, fatime));
        Projet supervision = projet(nour, "Supervision réseau", new Groupe(annee, rt, moussa));
        Projet capteurs = projet(idriss, "Capteurs", new Groupe(annee, rt, hawa));

        PeriodeSoutenance periode = new PeriodeSoutenance(rt, annee, new Reglages(lundi, lundi, LocalTime.of(8, 0),
                LocalTime.of(10, 0), 60, Set.of(DayOfWeek.values()), null, null), admin);
        em.persist(periode);
        Creneau huit = new Creneau(periode, new Plage(lundi, LocalTime.of(8, 0), LocalTime.of(9, 0)));
        Creneau neuf = new Creneau(periode, new Plage(lundi, LocalTime.of(9, 0), LocalTime.of(10, 0)));
        em.persist(huit);
        em.persist(neuf);
        Salle salle = new Salle("Salle A", 30, null);
        em.persist(salle);
        Planning planning = new Planning(rt, annee, Algorithme.GLOUTON, 0, responsable);
        Soutenance s1 = new Soutenance(planning, ldap, huit, salle);
        s1.ajouterMembre(kaltouma, RoleJury.PRESIDENT);
        s1.ajouterMembre(mariam, RoleJury.RAPPORTEUR);
        s1.ajouterMembre(idriss, RoleJury.ENCADRANT);
        Soutenance s2 = new Soutenance(planning, supervision, neuf, salle);
        s2.ajouterMembre(kaltouma, RoleJury.PRESIDENT);
        s2.ajouterMembre(ali, RoleJury.RAPPORTEUR);
        s2.ajouterMembre(yaya, RoleJury.EXAMINATEUR);
        planning.ajouter(s1);
        planning.ajouter(s2);
        planning.ajouter(new SoutenanceNonPlacee(planning, capteurs, new DiagnosticNonPlacees.Constat(
                capteurs.getId(), CauseNonPlacement.ENCADRANT_INDISPONIBLE, new Repartition(Map.of()), "Aucune place.")));
        if (publier) {
            planning.publier(responsable);
        }
        em.persist(planning);
        em.flush();
        em.clear();
        return planning.getId();
    }

    private Projet projet(Utilisateur encadrant, String titre, Groupe groupe) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return projets.save(new Projet(groupes.save(groupe), sujets.save(s)));
    }

    private Utilisateur enseignant(String nom, String prenom) {
        return connecte(new Utilisateur(nom, prenom, prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example",
                "x", Role.ENSEIGNANT));
    }

    private Utilisateur etudiant(String nom, String prenom) {
        return connecte(new Utilisateur(nom, prenom, prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example",
                "x", Role.ETUDIANT));
    }

    private Utilisateur connecte(Utilisateur u) {
        u.noterConnexion();
        return utilisateurs.save(u);
    }

    private void heure(Instant instant) {
        when(horloge.instant()).thenReturn(instant);
    }

    private void envoyerEtTraiter(long planning) throws Exception {
        envoyer(responsable, planning).andExpect(status().isAccepted());
        traiter(planning, NatureEnvoi.CONVOCATION);
    }

    /** Ce que ferait le fil des convocations pour le dernier envoi de cette nature, puis la fin de l'envoi. */
    private void traiter(long planning, NatureEnvoi nature) {
        traiterEnvoi(envoi(nature));
    }

    private void traiterEnvoi(long envoi) {
        em.flush();
        em.clear();
        expediteur.traiter(envoi);
        enCours.retirer(envoi);
        em.flush();
        em.clear();
    }

    private long envoi(NatureEnvoi nature) {
        em.flush();
        return jdbc.queryForObject("select max(id) from envoi_convocations where nature = ?", Long.class, nature.name());
    }

    /** Ce que fait une nouvelle génération : le planning disparaît. */
    private void supprimerPlanning(long planning) {
        em.flush();
        jdbc.update("delete from membre_jury where soutenance_id in (select id from soutenance where planning_id = ?)",
                planning);
        jdbc.update("delete from soutenance where planning_id = ?", planning);
        jdbc.update("delete from soutenance_non_placee where planning_id = ?", planning);
        jdbc.update("delete from planning where id = ?", planning);
        em.clear();
    }

    private Map<String, SimpleMailMessage> envoyes(int n) {
        ArgumentCaptor<SimpleMailMessage> capture = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(serveur, Mockito.times(n)).send(capture.capture());
        return capture.getAllValues().stream()
                .collect(Collectors.toMap(m -> m.getTo()[0], Function.identity(), (a, b) -> b));
    }

    private List<String> notifications(Utilisateur u) {
        em.flush();
        return jdbc.queryForList("select titre from notification where destinataire_id = ? order by id", String.class,
                u.getId());
    }

    private long version(long planning) {
        em.flush();
        return jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
    }

    private ResultActions envoyer(Utilisateur u, long planning) throws Exception {
        return mockMvc.perform(post("/api/plannings/" + planning + "/convocations").with(role(u))
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version(planning) + "}"));
    }

    private ResultActions apercu(Utilisateur u, long planning) throws Exception {
        return mockMvc.perform(get("/api/plannings/" + planning + "/retrait").with(role(u)));
    }

    private ResultActions retirer(Utilisateur u, long planning, String motif) throws Exception {
        String texte = motif == null ? "null" : "\"" + motif + "\"";
        return mockMvc.perform(post("/api/plannings/" + planning + "/retrait").with(role(u))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(planning) + ",\"motif\":" + texte + "}"));
    }

    private ResultActions historique(Utilisateur u) throws Exception {
        return mockMvc.perform(get("/api/plannings/retraits").param("filiereId", rt.getId().toString()).with(role(u)));
    }

    private ResultActions reprendre(Utilisateur u, long retrait) throws Exception {
        return mockMvc.perform(post("/api/plannings/retraits/" + retrait + "/reprise").with(role(u)));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
