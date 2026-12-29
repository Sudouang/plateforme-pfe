package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
 * US-78 : envoi des convocations d'un planning publié (H-27). Le serveur de messagerie est simulé :
 * chaque message envoyé est capturé, et un message peut être refusé à la demande.
 *
 * <p>Le scénario, en RT, un lundi, salle A : « Annuaire LDAP » à 8 h 00, binôme d'Abdel et Fatimé,
 * jury Kaltouma (présidente), Mariam (rapporteure), Idriss (encadrant) ; « Supervision réseau » à
 * 9 h 00, projet de Moussa encadré par Nour, encadrante externe invitée, jury Kaltouma, Ali et Yaya ;
 * « Capteurs », de Hawa, n'est pas placé. Fatimé ne s'est jamais connectée.
 *
 * <p>Ces tests tournent dans la transaction du test, qui n'est jamais validée : le fil des
 * convocations n'est donc pas lancé, et chaque test appelle lui-même {@link ExpediteurConvocations#traiter}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ConvocationsControllerTest {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);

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

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur nour;
    private Utilisateur abdel;
    private Utilisateur fatime;
    private Utilisateur moussa;
    private Utilisateur hawa;
    private Filiere rt;
    private Departement gi;
    private AnneeUniversitaire annee;
    private LocalDate lundi;

    @BeforeEach
    void preparer() {
        responsable = connecte(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x", Role.RESPONSABLE));
        admin = connecte(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x", Role.ADMINISTRATEUR));
        kaltouma = enseignant("Djibrine", "Kaltouma");
        mariam = enseignant("Moussa", "Mariam");
        idriss = enseignant("Saleh", "Idriss");
        nour = connecte(new Utilisateur("Hissein", "Nour", "n.hissein@entreprise.example", "x",
                Role.ENCADRANT_EXTERNE));
        abdel = etudiant("Mahamat", "Abdel");
        fatime = utilisateurs.save(new Utilisateur("Ali", "Fatimé", "fatime.ali@insta.example", "x", Role.ETUDIANT));
        moussa = etudiant("Adoum", "Moussa");
        hawa = etudiant("Ahmat", "Hawa");
        gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    /** US-54 : refusé hors de l'année active, accepté dès qu'elle le redevient. */
    @Test
    void lEnvoiDesConvocationsEstReserveALAnneeActive() throws Exception {
        long planning = scenario(true);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);
        envoyer(responsable, planning).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.NON_ACTIVE)));
        AnneesArchivees.rendreActive(em, jdbc, annee, true);
        envoyer(responsable, planning).andExpect(status().isAccepted());
    }

    /** US-54 : la reprise termine un envoi commencé, elle reste possible tant que l'année n'est pas archivée. */
    @Test
    void laRepriseDesConvocationsResteOuverteHorsDeLAnneeActive() throws Exception {
        long planning = scenario(true);
        doThrow(new MailSendException("Délai dépassé")).when(serveur).send(any(SimpleMailMessage.class));
        envoyer(responsable, planning).andExpect(status().isAccepted());
        traiter(planning);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);

        reprendre(responsable, planning).andExpect(status().is2xxSuccessful());
        em.flush();
    }

    @Test
    void lesConvocationsDUneAnneeArchiveeNePartentPlus() throws Exception {
        long planning = scenario(true);
        AnneesArchivees.archiver(em, jdbc, annee, admin);

        envoyer(responsable, planning).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.REFUS)));
    }

    /** US-54 : l'envoi écrit encore l'état de ses messages, l'archivage attend donc sa fin. */
    @Test
    void unEnvoiEnCoursBloqueLArchivagePuisSaRepriseEstRefusee() throws Exception {
        long planning = scenario(true);
        doThrow(new MailSendException("Délai dépassé")).when(serveur).send(any(SimpleMailMessage.class));
        envoyer(responsable, planning).andExpect(status().isAccepted());
        String envoi = "$.blocages[?(@.titre == '1 envoi d\\'e-mails est en cours')]";
        mockMvc.perform(get("/api/admin/annees/" + annee.getId() + "/controle").with(role(admin)))
                .andExpect(jsonPath(envoi + ".elements[0]", contains("Convocations")));

        traiter(planning);
        mockMvc.perform(get("/api/admin/annees/" + annee.getId() + "/controle").with(role(admin)))
                .andExpect(jsonPath(envoi, hasSize(0)));

        AnneesArchivees.archiver(em, jdbc, annee, admin);
        // Hibernate écrit à la validation : elle échoue, donc aucun message ne part.
        reprendre(responsable, planning);
        assertThatThrownBy(em::flush).hasStackTraceContaining(AnneesArchivees.REFUS);
    }

    @Test
    void chaquePersonneRecoitUnSeulMessageQuiListeSesSoutenances() throws Exception {
        long planning = scenario(true);

        convocations(responsable, planning).andExpect(status().isOk())
                .andExpect(jsonPath("$.apercu.jures").value(5))
                .andExpect(jsonPath("$.apercu.etudiants").value(3))
                .andExpect(jsonPath("$.apercu.externes").value(1))
                .andExpect(jsonPath("$.apercu.avis").value(1))
                .andExpect(jsonPath("$.apercu.nonConvoques").isEmpty())
                .andExpect(jsonPath("$.envoi").doesNotExist());

        envoyer(responsable, planning).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.envoi.auteur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.envoi.enCours").value(true))
                .andExpect(jsonPath("$.envoi.aEnvoyer").value(10));
        traiter(planning);

        Map<String, SimpleMailMessage> messages = envoyes(10);
        String date = JOUR.format(lundi);
        SimpleMailMessage presidente = messages.get(kaltouma.getEmail());
        assertThat(presidente.getSubject()).isEqualTo("Convocation : 2 soutenances de PFE (RT) – Plateforme PFE INSTA");
        assertThat(presidente.getText()).contains("Vous êtes convoqué(e) au jury de ces 2 soutenances de PFE de la "
                + "filière RT (Réseaux et télécommunications) :",
                "- " + Character.toUpperCase(date.charAt(0)) + date.substring(1) + ", de 8 h 00 à 9 h 00, Salle A\n"
                        + "  Projet : « Annuaire LDAP »\n"
                        + "  Étudiants : Abdel Mahamat et Fatimé Ali\n"
                        + "  Votre rôle : président\n"
                        + "  Jury : président Kaltouma Djibrine, rapporteur Mariam Moussa, encadrant Idriss Saleh\n",
                "de 9 h 00 à 10 h 00, Salle A\n  Projet : « Supervision réseau »",
                "Pour tout empêchement, contactez Brahim Oumar, responsable de la filière RT.",
                "Ce planning a été publié le ");
        assertThat(messages.get(mariam.getEmail()).getSubject())
                .isEqualTo("Convocation : soutenance de PFE le " + date + " à 8 h 00 – Plateforme PFE INSTA");

        SimpleMailMessage etudiant = messages.get(abdel.getEmail());
        assertThat(etudiant.getSubject()).isEqualTo("Convocation : votre soutenance de PFE le " + date + " à 8 h 00"
                + " – Plateforme PFE INSTA");
        assertThat(etudiant.getText()).contains("Votre soutenance de PFE de la filière RT", "Étudiants : Abdel Mahamat "
                + "et Fatimé Ali", "Jury : président Kaltouma Djibrine", "Pour toute question, contactez Brahim Oumar")
                .doesNotContain("Votre rôle", "pas encore connecté");
        String phrase = "Vous ne vous êtes pas encore connecté(e) à la plateforme. Si votre lien d'activation a "
                + "expiré, demandez-en un nouveau à l'administrateur.";
        assertThat(messages.get(fatime.getEmail()).getText()).contains(phrase);
        // Seule Fatimé ne s'est jamais connectée : les neuf autres, déjà connectés, n'ont pas cette phrase.
        assertThat(messages.entrySet().stream().filter(m -> m.getValue().getText().contains("pas encore connecté"))
                .map(Map.Entry::getKey)).containsExactly(fatime.getEmail());

        SimpleMailMessage externe = messages.get(nour.getEmail());
        assertThat(externe.getSubject()).startsWith("Invitation : soutenance de PFE le " + date + " à 9 h 00");
        assertThat(externe.getText()).contains("Vous encadrez ce projet de PFE", "Votre rôle : invité(e), encadrant "
                + "du projet", "Jury : président Kaltouma Djibrine, rapporteur Ali Mahamat, examinateur Yaya Djibrine",
                "Un examinateur de l'INSTA siège dans le jury à votre place : votre absence n'empêche pas la soutenance.");

        SimpleMailMessage avis = messages.get(hawa.getEmail());
        assertThat(avis.getSubject()).startsWith("Votre soutenance de PFE n'est pas encore planifiée");
        assertThat(avis.getText()).contains("La soutenance de votre projet « Capteurs » n'a pas encore de date",
                "Le responsable de la filière vous informera dès qu'elle sera planifiée.").doesNotContain("Jury :");

        // Aucun message ne cite d'adresse, ni ne dit le planning « définitif ».
        messages.values().forEach(m -> assertThat(m.getText()).doesNotContain("@", "définitif"));
        assertThat(notifications(kaltouma)).containsExactly("Convocation à un jury de soutenance");
        assertThat(notifications(hawa)).containsExactly("Soutenance pas encore planifiée");
        assertThat(jdbc.queryForObject("select count(*) from notification where lien = '/soutenances/mes-soutenances' and titre in "
                + "('Convocation à un jury de soutenance', 'Invitation à une soutenance', "
                + "'Votre soutenance est planifiée', 'Soutenance pas encore planifiée')", Long.class)).isEqualTo(10);

        convocations(admin, planning).andExpect(jsonPath("$.envoi.acceptees").value(10))
                .andExpect(jsonPath("$.envoi.echecs").value(0))
                .andExpect(jsonPath("$.envoi.aEnvoyer").value(0))
                .andExpect(jsonPath("$.envoi.interrompu").value(false));
    }

    @Test
    void unEchecAuMilieuNArretePasLesAutresEtLaRepriseNEnvoieQueLesManquants() throws Exception {
        long planning = scenario(true);
        doThrow(new MailSendException("Délai dépassé")).when(serveur)
                .send(argThat((SimpleMailMessage m) -> m.getTo()[0].equals(mariam.getEmail())));
        envoyer(responsable, planning).andExpect(status().isAccepted());
        traiter(planning);

        assertThat(envoyes(10)).hasSize(10);
        convocations(responsable, planning).andExpect(jsonPath("$.envoi.acceptees").value(9))
                .andExpect(jsonPath("$.envoi.echecs").value(1));
        assertThat(statut(mariam)).isEqualTo("ECHEC");

        Mockito.reset(serveur);
        reprendre(responsable, planning).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.envoi.aEnvoyer").value(1))
                .andExpect(jsonPath("$.envoi.enCours").value(true));
        // Tant que l'envoi tourne, une nouvelle reprise est refusée.
        reprendre(admin, planning).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "L'envoi des convocations est encore en cours : attendez qu'il se termine pour reprendre les messages "
                        + "manquants."));
        traiter(planning);

        assertThat(envoyes(1)).containsOnlyKeys(mariam.getEmail());
        assertThat(statut(mariam)).isEqualTo("ACCEPTEE");
        // La reprise ne crée pas de seconde notification.
        assertThat(notifications(mariam)).hasSize(1);
        reprendre(responsable, planning).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value(startsWith("Aucun message à reprendre")));
    }

    @Test
    void unCompteDesactiveNEstPasConvoqueMaisLEstALaRepriseUneFoisReactive() throws Exception {
        long planning = scenario(true);
        jdbc.update("update utilisateur set actif = false where id = ?", mariam.getId());
        em.clear();

        convocations(responsable, planning).andExpect(jsonPath("$.apercu.jures").value(4))
                .andExpect(jsonPath("$.apercu.nonConvoques", contains("Mariam Moussa")));
        envoyer(responsable, planning).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.envoi.nonConvoques").value(1))
                .andExpect(jsonPath("$.envoi.nomsNonConvoques", contains("Mariam Moussa")));
        traiter(planning);
        assertThat(envoyes(9)).doesNotContainKey(mariam.getEmail());
        assertThat(notifications(mariam)).isEmpty();

        // Toujours désactivée : rien à reprendre.
        reprendre(responsable, planning).andExpect(status().isConflict());

        jdbc.update("update utilisateur set actif = true where id = ?", mariam.getId());
        em.clear();
        Mockito.reset(serveur);
        reprendre(responsable, planning).andExpect(status().isAccepted());
        traiter(planning);
        assertThat(envoyes(1)).containsOnlyKeys(mariam.getEmail());
        assertThat(notifications(mariam)).containsExactly("Convocation à un jury de soutenance");
        convocations(responsable, planning).andExpect(jsonPath("$.envoi.acceptees").value(10))
                .andExpect(jsonPath("$.envoi.nonConvoques").value(0));
    }

    @Test
    void lesDoublonsLeBrouillonEtLePerimetreSontRefuses() throws Exception {
        long brouillon = scenario(false);
        envoyer(responsable, brouillon).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Les convocations ne partent que d'un planning publié : publiez d'abord le planning de RT."));
        reprendre(responsable, brouillon).andExpect(status().isConflict());
        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ? where id = ?",
                responsable.getId(), brouillon);
        em.clear();
        long planning = brouillon;

        // Un autre responsable ne voit pas ce planning ; un étudiant n'y a pas accès.
        Utilisateur autre = connecte(new Utilisateur("Issa", "Zara", "z.issa@insta.example", "x", Role.RESPONSABLE));
        filieres.save(new Filiere("GC", "Génie civil", Niveau.LICENCE, gi, autre));
        convocations(autre, planning).andExpect(status().isNotFound());
        envoyer(autre, planning).andExpect(status().isNotFound());
        convocations(abdel, planning).andExpect(status().isForbidden());

        mockMvc.perform(post("/api/plannings/" + planning + "/convocations").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + (version(planning) + 1) + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le planning a changé depuis son affichage : la page va se recharger."));
        envoyer(responsable, planning).andExpect(status().isAccepted());
        // Double clic, puis une seconde personne : déjà envoyé, avec qui et quand.
        String deja = "Les convocations de RT ont déjà été envoyées par Brahim Oumar le ";
        envoyer(responsable, planning).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(startsWith(deja), endsWith(" : la page va se recharger."))));
        envoyer(admin, planning).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(startsWith(deja)));
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations", Long.class)).isEqualTo(1);
    }

    @Test
    void uneFiliereSansResponsableEtUnePublicationNouvelle() throws Exception {
        Filiere gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        Projet portail = projet(gl, idriss, "Portail client", new Groupe(annee, gl, moussa));
        PlanningsEssai.uneSoutenance(em, gl, annee, portail, admin, true);
        long planning = jdbc.queryForObject("select id from planning where filiere_id = ?", Long.class, gl.getId());
        em.clear();

        envoyer(admin, planning).andExpect(status().isAccepted());
        traiter(planning);
        assertThat(envoyes(2).get(moussa.getEmail()).getText()).contains("Pour toute question, contactez "
                + "l'administration de l'INSTA : la filière GL n'a pas de responsable désigné.");

        // Une nouvelle publication du même planning (US-79) permet un nouvel envoi.
        jdbc.update("update planning set publie_le = publie_le + interval '1' hour where id = ?", planning);
        em.clear();
        convocations(admin, planning).andExpect(jsonPath("$.envoi").doesNotExist());
        envoyer(admin, planning).andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations", Long.class)).isEqualTo(2);

        // Le planning supprimé (nouvelle génération), la trace reste, sans lien vers lui.
        enCours.retirer(envoi(planning));
        jdbc.update("delete from membre_jury");
        jdbc.update("delete from soutenance");
        jdbc.update("delete from planning where id = ?", planning);
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations where planning_id is null "
                + "and filiere_id = ?", Long.class, gl.getId())).isEqualTo(2);
    }

    @Test
    void unEnvoiInterrompuParUnRedemarrageSeReprend() throws Exception {
        long planning = scenario(true);
        envoyer(responsable, planning).andExpect(status().isAccepted());
        // Redémarrage : plus rien ne tourne, mais les messages sont restés « à envoyer ».
        enCours.retirer(envoi(planning));
        convocations(responsable, planning).andExpect(jsonPath("$.envoi.enCours").value(false))
                .andExpect(jsonPath("$.envoi.interrompu").value(true))
                .andExpect(jsonPath("$.envoi.aEnvoyer").value(10));

        reprendre(responsable, planning).andExpect(status().isAccepted());
        traiter(planning);
        assertThat(envoyes(10)).hasSize(10);
        assertThat(notifications(abdel)).hasSize(1);
        convocations(responsable, planning).andExpect(jsonPath("$.envoi.interrompu").value(false))
                .andExpect(jsonPath("$.envoi.acceptees").value(10));
    }

    /** Le scénario décrit en tête de classe ; renvoie l'identifiant du planning de RT. */
    private long scenario(boolean publier) {
        Utilisateur ali = enseignant("Mahamat", "Ali");
        Utilisateur yaya = enseignant("Djibrine", "Yaya");
        Projet ldap = projet(rt, idriss, "Annuaire LDAP", GroupesEssai.binome(annee, rt, abdel, fatime));
        Projet supervision = projet(rt, nour, "Supervision réseau", new Groupe(annee, rt, moussa));
        Projet capteurs = projet(rt, idriss, "Capteurs", new Groupe(annee, rt, hawa));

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

    private Projet projet(Filiere f, Utilisateur encadrant, String titre, Groupe groupe) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(f), List.of("Linux")));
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

    /** Un compte déjà activé : la personne s'est connectée au moins une fois. */
    private Utilisateur connecte(Utilisateur u) {
        u.noterConnexion();
        return utilisateurs.save(u);
    }

    /** Ce que ferait le fil des convocations après la validation, puis la fin de l'envoi. */
    private void traiter(long planning) {
        em.flush();
        em.clear();
        Long envoi = envoi(planning);
        expediteur.traiter(envoi);
        enCours.retirer(envoi);
        em.flush();
        em.clear();
    }

    private Long envoi(long planning) {
        return jdbc.queryForObject("select max(id) from envoi_convocations where planning_id = ?", Long.class, planning);
    }

    /** Les messages acceptés par le serveur simulé, par adresse ; il doit y en avoir {@code n}. */
    private Map<String, SimpleMailMessage> envoyes(int n) {
        ArgumentCaptor<SimpleMailMessage> capture = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(serveur, Mockito.times(n)).send(capture.capture());
        return capture.getAllValues().stream()
                .collect(Collectors.toMap(m -> m.getTo()[0], Function.identity()));
    }

    private String statut(Utilisateur u) {
        return jdbc.queryForObject("select statut from convocation where destinataire_id = ?", String.class, u.getId());
    }

    private List<String> notifications(Utilisateur u) {
        return jdbc.queryForList("select titre from notification where destinataire_id = ?", String.class, u.getId());
    }

    private long version(long planning) {
        return jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
    }

    private ResultActions convocations(Utilisateur u, long planning) throws Exception {
        return mockMvc.perform(get("/api/plannings/" + planning + "/convocations").with(role(u)));
    }

    private ResultActions envoyer(Utilisateur u, long planning) throws Exception {
        return mockMvc.perform(post("/api/plannings/" + planning + "/convocations").with(role(u))
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":" + version(planning) + "}"));
    }

    private ResultActions reprendre(Utilisateur u, long planning) throws Exception {
        return mockMvc.perform(post("/api/plannings/" + planning + "/convocations/reprise").with(role(u)));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
