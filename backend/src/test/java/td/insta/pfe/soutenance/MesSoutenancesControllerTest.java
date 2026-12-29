package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.soutenance.EvenementsConvocations.ConvocationNotifiee;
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
 * US-48 : « Mes soutenances » (H-29). L'horloge est un double, fixé par chaque test.
 *
 * <p>Le scénario : en RT, le lundi, salle A, « Annuaire LDAP » à 8 h 00 (Abdel et Fatimé ; jury
 * Kaltouma présidente, Mariam rapporteure, Idriss encadrant) et « Supervision réseau » à 9 h 00
 * (Moussa ; encadrée par Nour, encadrante externe invitée ; jury Kaltouma, Ali, Yaya) ; salle B,
 * « Routage » à 9 h 00 (Zara ; encadrée aussi par Nour ; jury Idriss, Mariam, Yaya) ; « Capteurs »,
 * de Hawa, n'est pas placé. En IG, le même lundi à 7 h 00, « Base de données », où Kaltouma préside,
 * avec Hassane rapporteur et Mariam encadrante.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MesSoutenancesControllerTest {

    private static final String URL = "/api/soutenances/mes-soutenances";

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
    private ApplicationEventPublisher evenements;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @Autowired
    private EntityManagerFactory emf;

    @MockitoBean
    private JavaMailSender serveur;

    @MockitoBean
    private Clock horloge;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur ali;
    private Utilisateur yaya;
    private Utilisateur nour;
    private Utilisateur abdel;
    private Utilisateur hawa;
    private Filiere rt;
    private Filiere ig;
    private AnneeUniversitaire annee;
    private LocalDate lundi;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x", Role.ADMINISTRATEUR));
        kaltouma = personne("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        mariam = personne("Moussa", "Mariam", Role.ENSEIGNANT);
        idriss = personne("Saleh", "Idriss", Role.ENSEIGNANT);
        ali = personne("Mahamat", "Ali", Role.ENSEIGNANT);
        yaya = personne("Djibrine", "Yaya", Role.ENSEIGNANT);
        nour = utilisateurs.save(new Utilisateur("Hissein", "Nour", "n.hissein@entreprise.example", "x",
                Role.ENCADRANT_EXTERNE));
        abdel = personne("Mahamat", "Abdel", Role.ETUDIANT);
        hawa = personne("Ahmat", "Hawa", Role.ETUDIANT);
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        ig = filieres.save(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, null));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        heure(lundi, LocalTime.of(6, 0));
    }

    @Test
    void chacunVoitSesSoutenancesPublieesAvecLeJuryCommeDansSaConvocation() throws Exception {
        scenario(true);

        mes(abdel).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].soutenanceId").isNumber())
                .andExpect(jsonPath("$[0].filiereCode").value("RT"))
                .andExpect(jsonPath("$[0].filiereNom").value("Réseaux et télécommunications"))
                .andExpect(jsonPath("$[0].planifiee").value(true))
                .andExpect(jsonPath("$[0].date").value(lundi.toString()))
                .andExpect(jsonPath("$[0].heureDebut").value("08:00:00"))
                .andExpect(jsonPath("$[0].heureFin").value("09:00:00"))
                .andExpect(jsonPath("$[0].salle").value("Salle A"))
                .andExpect(jsonPath("$[0].projet").value("Annuaire LDAP"))
                .andExpect(jsonPath("$[0].etudiants", contains("Abdel Mahamat", "Fatimé Ali")))
                .andExpect(jsonPath("$[0].jury[*].role", contains("président", "rapporteur", "encadrant")))
                .andExpect(jsonPath("$[0].jury[*].nom", contains("Kaltouma Djibrine", "Mariam Moussa", "Idriss Saleh")))
                .andExpect(jsonPath("$[0].role").value(nullValue()))
                .andExpect(jsonPath("$[0].passee").value(false));

        mes(ali).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].projet").value("Supervision réseau"))
                .andExpect(jsonPath("$[0].role").value("rapporteur"))
                .andExpect(jsonPath("$[0].jury[*].role", contains("président", "rapporteur", "examinateur")));

        // Le responsable de RT ne siège nulle part : rien, même s'il a publié le planning.
        mes(responsable).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void lEncadrantExterneVoitLesSoutenancesDeSesDeuxProjetsCommeInvite() throws Exception {
        scenario(true);

        mes(nour).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].projet", contains("Supervision réseau", "Routage")))
                .andExpect(jsonPath("$[*].salle", contains("Salle A", "Salle B")))
                .andExpect(jsonPath("$[*].role",
                        contains("invité(e), encadrant du projet", "invité(e), encadrant du projet")))
                .andExpect(jsonPath("$[0].jury[*].nom", contains("Kaltouma Djibrine", "Ali Mahamat", "Yaya Djibrine")));
    }

    @Test
    void unJureDeDeuxFilieresVoitToutTrieParDatePuisHeureMemeUneFiliereDesactivee() throws Exception {
        scenario(true);
        // IG est désactivée après la publication : ses soutenances restent visibles.
        jdbc.update("update filiere set actif = false where id = ?", ig.getId());
        em.clear();

        mes(kaltouma).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].filiereCode", contains("IG", "RT", "RT")))
                .andExpect(jsonPath("$[*].heureDebut", contains("07:00:00", "08:00:00", "09:00:00")))
                .andExpect(jsonPath("$[*].role", contains("président", "président", "président")));
    }

    @Test
    void unProjetNonPlaceDitPasEncorePlanifieeSansMotifNiAdresseNiPenalites() throws Exception {
        scenario(true);

        String corps = mes(hawa).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].soutenanceId").value(nullValue()))
                .andExpect(jsonPath("$[0].planifiee").value(false))
                .andExpect(jsonPath("$[0].projet").value("Capteurs"))
                .andExpect(jsonPath("$[0].etudiants", contains("Hawa Ahmat")))
                .andExpect(jsonPath("$[0].date").value(nullValue()))
                .andExpect(jsonPath("$[0].salle").value(nullValue()))
                .andExpect(jsonPath("$[0].jury", hasSize(0)))
                .andExpect(jsonPath("$[0].passee").value(false))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("Aucune place", "ENCADRANT_INDISPONIBLE", "motif", "cause", "penalite",
                "score");
        for (Utilisateur u : List.of(kaltouma, nour, abdel)) {
            assertThat(mes(u).andReturn().getResponse().getContentAsString()).doesNotContain("@");
        }
    }

    @Test
    void uneSoutenanceEstPasseeAPartirDeSonHeureDeFinALHeureDeNDjamena() throws Exception {
        scenario(true);

        heure(lundi, LocalTime.of(8, 59, 59, 999_000_000));
        mes(abdel).andExpect(jsonPath("$[0].passee").value(false));

        heure(lundi, LocalTime.of(9, 0));
        mes(abdel).andExpect(jsonPath("$[0].passee").value(true));
        // La suivante finit à 10 h 00 : pas encore passée.
        mes(ali).andExpect(jsonPath("$[0].passee").value(false));
    }

    @Test
    void lesMembresDuJuryNotentDesLeDebutPasLesEtudiantsNiLEncadrantExterne() throws Exception {
        scenario(true);

        heure(lundi, LocalTime.of(7, 59, 59, 999_000_000));
        mes(idriss).andExpect(jsonPath("$[0].aNoter").isNumber()).andExpect(jsonPath("$[0].commencee").value(false));
        heure(lundi, LocalTime.of(8, 0));
        mes(idriss).andExpect(jsonPath("$[0].commencee").value(true));
        mes(abdel).andExpect(jsonPath("$[0].aNoter").value(nullValue()));
        mes(nour).andExpect(jsonPath("$[0].aNoter").value(nullValue()));
    }

    @Test
    void unBrouillonNeMontreRienPuisLaPublicationRetireeNonPlusEtLaNouvelleSi() throws Exception {
        long planning = scenario(false);
        mes(kaltouma).andExpect(status().isOk()).andExpect(jsonPath("$[*].filiereCode", contains("IG")));

        Planning p = em.find(Planning.class, planning);
        p.publier(responsable);
        em.flush();
        em.clear();
        mes(kaltouma).andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(post("/api/plannings/" + planning + "/retrait").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(planning) + ",\"motif\":\"Présidente malade ce jour-là\"}"))
                .andExpect(status().isOk());
        em.flush();
        em.clear();
        // Après le retrait : ni le brouillon, ni le retrait, ni son motif.
        String corps = mes(abdel).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).isEqualTo("[]");
        mes(kaltouma).andExpect(jsonPath("$[*].filiereCode", contains("IG")));

        p = em.find(Planning.class, planning);
        p.publier(responsable);
        em.flush();
        em.clear();
        mes(abdel).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].projet").value("Annuaire LDAP"));
    }

    @Test
    void sansAnneeActiveLaListeEstVide() throws Exception {
        scenario(true);
        jdbc.update("update annee_universitaire set active = null");
        em.clear();

        mes(kaltouma).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void lAdministrateurNAPasCettePageEtLAnonymeNonPlus() throws Exception {
        mes(admin).andExpect(status().isForbidden());
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @Test
    void lIdentiteVientDuJetonEtJamaisDUnParametre() throws Exception {
        scenario(true);

        mockMvc.perform(get(URL).param("utilisateurId", kaltouma.getId().toString()).with(role(abdel)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].projet").value("Annuaire LDAP"));
    }

    @Test
    void leNombreDeRequetesNeDependPasDuNombreDeSoutenances() throws Exception {
        long planning = scenario(true);
        long petit = requetes(kaltouma);

        // Dix soutenances de plus, chacune avec un jury et un étudiant différents.
        ajouterSoutenances(planning, 10);
        long grand = requetes(kaltouma);

        assertThat(grand).isEqualTo(petit);
        assertThat(petit).isLessThan(20);
    }

    @Test
    void lesNotificationsDesConvocationsMenentAMesSoutenances() {
        evenements.publishEvent(new ConvocationNotifiee(abdel.getEmail(), "Votre soutenance est planifiée", "Lundi"));
        em.flush();

        assertThat(jdbc.queryForObject("select lien from notification where destinataire_id = ?", String.class,
                abdel.getId())).isEqualTo("/soutenances/mes-soutenances");
    }

    // ---------------------------------------------------------------------------------------------

    private long scenario(boolean publierRt) {
        Utilisateur fatime = personne("Ali", "Fatimé", Role.ETUDIANT);
        Utilisateur moussa = personne("Adoum", "Moussa", Role.ETUDIANT);
        Utilisateur zara = personne("Hassan", "Zara", Role.ETUDIANT);
        Utilisateur haoua = personne("Issa", "Haoua", Role.ETUDIANT);
        Projet ldap = projet(rt, idriss, "Annuaire LDAP", GroupesEssai.binome(annee, rt, abdel, fatime));
        Projet supervision = projet(rt, nour, "Supervision réseau", new Groupe(annee, rt, moussa));
        Projet routage = projet(rt, nour, "Routage", new Groupe(annee, rt, zara));
        Projet capteurs = projet(rt, idriss, "Capteurs", new Groupe(annee, rt, hawa));
        Projet bases = projet(ig, mariam, "Base de données", new Groupe(annee, ig, haoua));

        Creneau huit = creneau(rt, LocalTime.of(8, 0));
        Creneau neuf = new Creneau(huit.getPeriode(), new Plage(lundi, LocalTime.of(9, 0), LocalTime.of(10, 0)));
        em.persist(neuf);
        Salle a = salle("Salle A");
        Salle b = salle("Salle B");

        Planning planning = new Planning(rt, annee, Algorithme.GLOUTON, 0, responsable);
        planning.ajouter(soutenance(planning, ldap, huit, a, kaltouma, mariam, idriss, RoleJury.ENCADRANT));
        planning.ajouter(soutenance(planning, supervision, neuf, a, kaltouma, ali, yaya, RoleJury.EXAMINATEUR));
        planning.ajouter(soutenance(planning, routage, neuf, b, idriss, mariam, yaya, RoleJury.EXAMINATEUR));
        planning.ajouter(new SoutenanceNonPlacee(planning, capteurs, new DiagnosticNonPlacees.Constat(
                capteurs.getId(), CauseNonPlacement.ENCADRANT_INDISPONIBLE, new Repartition(Map.of()), "Aucune place.")));
        if (publierRt) {
            planning.publier(responsable);
        }
        em.persist(planning);

        Planning planningIg = new Planning(ig, annee, Algorithme.GLOUTON, 0, responsable);
        Utilisateur hassane = personne("Brahim", "Hassane", Role.ENSEIGNANT);
        planningIg.ajouter(soutenance(planningIg, bases, creneau(ig, LocalTime.of(7, 0)), salle("Salle C"), kaltouma,
                hassane, mariam, RoleJury.ENCADRANT));
        planningIg.publier(responsable);
        em.persist(planningIg);
        em.flush();
        em.clear();
        return planning.getId();
    }

    private void ajouterSoutenances(long planningId, int n) {
        Planning planning = em.find(Planning.class, planningId);
        Creneau creneau = creneau(rt, LocalTime.of(10, 0));
        for (int i = 0; i < n; i++) {
            Utilisateur p = personne("President" + i, "Essai", Role.ENSEIGNANT);
            Utilisateur r = personne("Rapporteur" + i, "Essai", Role.ENSEIGNANT);
            Utilisateur e = personne("Encadrant" + i, "Essai", Role.ENSEIGNANT);
            Utilisateur etu = personne("Etudiant" + i, "Essai", Role.ETUDIANT);
            Projet projet = projet(rt, e, "Projet " + i, new Groupe(annee, rt, etu));
            planning.ajouter(soutenance(planning, projet, creneau, salle("Salle " + i), p, r, e, RoleJury.ENCADRANT));
        }
        em.flush();
        em.clear();
    }

    /** Les requêtes SQL d'un appel de la page, sans rien dans le cache de la session. */
    private long requetes(Utilisateur u) throws Exception {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        em.clear();
        stats.clear();
        mes(u).andExpect(status().isOk());
        long n = stats.getPrepareStatementCount();
        stats.setStatisticsEnabled(false);
        return n;
    }

    private Soutenance soutenance(Planning planning, Projet projet, Creneau creneau, Salle salle, Utilisateur president,
            Utilisateur rapporteur, Utilisateur troisieme, RoleJury roleTroisieme) {
        Soutenance s = new Soutenance(planning, projet, creneau, salle);
        s.ajouterMembre(president, RoleJury.PRESIDENT);
        s.ajouterMembre(rapporteur, RoleJury.RAPPORTEUR);
        s.ajouterMembre(troisieme, roleTroisieme);
        return s;
    }

    private Creneau creneau(Filiere filiere, LocalTime debut) {
        PeriodeSoutenance periode = em.createQuery(
                "select p from PeriodeSoutenance p where p.filiere = :f", PeriodeSoutenance.class)
                .setParameter("f", filiere).getResultStream().findFirst().orElse(null);
        if (periode == null) {
            periode = new PeriodeSoutenance(filiere, annee, new Reglages(lundi, lundi, LocalTime.of(7, 0),
                    LocalTime.of(12, 0), 60, Set.of(DayOfWeek.values()), null, null), admin);
            em.persist(periode);
        }
        Creneau c = new Creneau(periode, new Plage(lundi, debut, debut.plusHours(1)));
        em.persist(c);
        return c;
    }

    private Salle salle(String nom) {
        Salle s = new Salle(nom, 30, null);
        em.persist(s);
        return s;
    }

    private Projet projet(Filiere filiere, Utilisateur encadrant, String titre, Groupe groupe) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(filiere), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return projets.save(new Projet(groupes.save(groupe), sujets.save(s)));
    }

    private Utilisateur personne(String nom, String prenom, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private void heure(LocalDate jour, LocalTime heure) {
        Instant instant = jour.atTime(heure).atZone(Fuseau.TCHAD).toInstant();
        when(horloge.instant()).thenReturn(instant);
    }

    private long version(long planning) {
        em.flush();
        return jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
    }

    private ResultActions mes(Utilisateur u) throws Exception {
        return mockMvc.perform(get(URL).with(role(u)));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
