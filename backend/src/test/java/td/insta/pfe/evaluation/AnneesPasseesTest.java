package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-54 : lire les années passées. L'année « avant » n'est plus active : en RT, « Annuaire » (Abdel et
 * Fatimé) et « Capteurs » (Hawa, jury présidé par Brahim, responsable de RT) ; en IG, « Paie » (Zara). L'année active n'a encore
 * qu'« Annuaire 2 », où Abdel recommence seul. Une troisième année est préparée, mais n'a pas commencé.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnneesPasseesTest {

    private static final String RESULTATS = "/api/filieres/resultats";
    private static final String PRECEDENTES = "/api/soutenances/mes-soutenances/annees-precedentes";
    private static final String MES_RESULTATS = "/api/soutenances/mes-resultats";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @Autowired
    private EntityManagerFactory emf;

    private Utilisateur brahim;
    private Utilisateur haoua;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur idriss;
    private Utilisateur abdel;
    private Utilisateur fatime;
    private Utilisateur hawa;
    private Utilisateur zara;
    private Filiere rt;
    private Filiere ig;
    private AnneeUniversitaire avant;
    private AnneeUniversitaire active;
    private AnneeUniversitaire future;
    private Long annuaire;
    private Long capteurs;
    private Long paie;
    private Long annuaire2;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        haoua = compte("Issa", "Haoua", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        kaltouma = compte("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        idriss = compte("Saleh", "Idriss", Role.ENSEIGNANT);
        abdel = compte("Mahamat", "Abdel", Role.ETUDIANT);
        fatime = compte("Ali", "Fatimé", Role.ETUDIANT);
        hawa = compte("Ahmat", "Hawa", Role.ETUDIANT);
        zara = compte("Hassan", "Zara", Role.ETUDIANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, haoua));
        avant = annee(-500);
        active = annee(-60);
        future = annee(310);
        AnneesArchivees.rendreActive(em, jdbc, active, true);

        for (Filiere f : List.of(rt, ig)) {
            grille(f, avant);
            grille(f, active);
        }
        annuaire = planning(rt, avant, projet("Annuaire", GroupesEssai.binome(avant, rt, abdel, fatime)), kaltouma);
        capteurs = PlanningsEssai.ajouter(em, annuaire, projet("Capteurs", new Groupe(avant, rt, hawa)),
                Map.of(RoleJury.PRESIDENT, brahim, RoleJury.ENCADRANT, idriss));
        paie = planning(ig, avant, projet("Paie", new Groupe(avant, ig, zara)), kaltouma);
        annuaire2 = planning(rt, active, projet("Annuaire 2", new Groupe(active, rt, abdel)), kaltouma);
    }

    @Test
    void lAnneeActiveEstChoisieParDefautEtUneAnneePasseeSeLit() throws Exception {
        noter(annuaire, "12", "15");
        lire(admin, RESULTATS).andExpect(jsonPath("$.annee.libelle").value(active.getLibelle()))
                .andExpect(jsonPath("$.annee.etat").value("ACTIVE"))
                // L'année qui n'a pas commencé n'est pas proposée.
                .andExpect(jsonPath("$.annees[*].libelle", contains(active.getLibelle(), avant.getLibelle())))
                .andExpect(jsonPath("$.annees[*].etat", contains("ACTIVE", "NON_ACTIVE")))
                .andExpect(jsonPath("$.filieres[1].soutenances[*].projet", contains("Annuaire 2")));

        lire(admin, de(avant)).andExpect(jsonPath("$.annee.id").value(avant.getId()))
                .andExpect(jsonPath("$.annee.etat").value("NON_ACTIVE"))
                .andExpect(jsonPath("$.filieres[*].code", contains("IG", "RT")))
                .andExpect(jsonPath("$.filieres[1].soutenances[*].projet", contains("Annuaire", "Capteurs")))
                .andExpect(jsonPath("$.filieres[1].soutenances[0].noteFinale").value(13.5));

        AnneesArchivees.archiver(em, jdbc, avant, admin);
        lire(admin, de(avant)).andExpect(jsonPath("$.annee.etat").value("ARCHIVEE"))
                .andExpect(jsonPath("$.filieres[1].soutenances[0].noteFinale").value(13.5));
    }

    @Test
    void uneAnneeInconnueOuPasCommenceeEstIntrouvable() throws Exception {
        for (String id : List.of("999999", future.getId().toString())) {
            appeler(admin, RESULTATS + "?anneeId=" + id).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Année universitaire introuvable."));
        }
    }

    /** Changer l'identifiant de l'année ou de la soutenance n'ouvre jamais une autre filière. */
    @Test
    void leResponsableNeLitQueSesFilieresPourUneAnneePasseeAussi() throws Exception {
        noter(annuaire, "12", "15");
        noter(paie, "9", "11");
        String corps = lire(haoua, de(avant)).andExpect(jsonPath("$.filieres[*].code", contains("IG")))
                .andExpect(jsonPath("$.filieres[0].soutenances[0].noteFinale").value(10))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("Annuaire", "13.5", "RT");
        lire(brahim, de(avant)).andExpect(jsonPath("$.filieres[*].code", contains("RT")));

        appeler(brahim, pv(annuaire)).andExpect(status().isOk());
        appeler(haoua, pv(annuaire)).andExpect(status().isNotFound());
        appeler(brahim, pv(paie)).andExpect(status().isNotFound());
        for (Utilisateur u : List.of(kaltouma, abdel)) {
            appeler(u, de(avant)).andExpect(status().isForbidden());
            appeler(u, pv(annuaire)).andExpect(status().isForbidden());
        }
    }

    @Test
    void leProcesVerbalResteDisponibleAvecLesMemesConditions() throws Exception {
        appeler(brahim, pv(annuaire)).andExpect(status().isConflict());
        noter(annuaire, "12", "15");
        appeler(brahim, pv(annuaire)).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PDF));
        AnneesArchivees.archiver(em, jdbc, avant, admin);
        appeler(brahim, pv(annuaire)).andExpect(status().isOk());
        appeler(admin, pv(annuaire)).andExpect(status().isOk());

        jdbc.update("update planning set publie_le = null, publie_par_id = null");
        appeler(brahim, pv(annuaire)).andExpect(status().isConflict());
    }

    /** Brahim préside « Capteurs » : les notes des autres restent masquées, sans dire qui devrait valider. */
    @Test
    void celuiQuiSiegeNeVoitToujoursQueSesNotesTantQueRienNEstPublie() throws Exception {
        noter(capteurs, "10", "17.25");
        String capteursJson = "$.filieres[0].soutenances[1]";
        String corps = lire(brahim, de(avant)).andExpect(jsonPath(capteursJson + ".vousSiegez").value(true))
                .andExpect(jsonPath(capteursJson + ".jury[1].notes").value(nullValue()))
                .andExpect(jsonPath(capteursJson + ".quiValide").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("17.25");
    }

    @Test
    void sansAnneeActiveLeChoixResteEtLEtudiantRetrouveToutesSesAnnees() throws Exception {
        AnneesArchivees.rendreActive(em, jdbc, active, false);
        lire(admin, RESULTATS).andExpect(jsonPath("$.annee").value(nullValue()))
                .andExpect(jsonPath("$.annees", hasSize(2))).andExpect(jsonPath("$.filieres", empty()));
        lire(admin, de(avant)).andExpect(jsonPath("$.filieres", hasSize(2)));

        assertThat(corps(abdel, "/api/soutenances/mes-soutenances")).isEqualTo("[]");
        lire(abdel, PRECEDENTES)
                .andExpect(jsonPath("$[*].annee", contains(active.getLibelle(), avant.getLibelle())));
    }

    @Test
    void lEtudiantRelitSaSoutenancePasseeEtLaDistingueDeCelleDeLAnnee() throws Exception {
        lire(abdel, "/api/soutenances/mes-soutenances").andExpect(jsonPath("$[*].projet", contains("Annuaire 2")));
        lire(abdel, PRECEDENTES).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].annee").value(avant.getLibelle()))
                .andExpect(jsonPath("$[0].soutenances", hasSize(1)))
                .andExpect(jsonPath("$[0].soutenances[0].soutenanceId").value(annuaire))
                .andExpect(jsonPath("$[0].soutenances[0].projet").value("Annuaire"))
                .andExpect(jsonPath("$[0].soutenances[0].date").value(avant.getDateDebut().plusDays(7).toString()))
                .andExpect(jsonPath("$[0].soutenances[0].salle").isNotEmpty())
                .andExpect(jsonPath("$[0].soutenances[0].jury[*].nom", contains("Kaltouma Djibrine", "Idriss Saleh")))
                .andExpect(jsonPath("$[0].soutenances[0].passee").value(true));

        // Archivée, l'année se lit de la même façon.
        String reponse = corps(abdel, PRECEDENTES);
        AnneesArchivees.archiver(em, jdbc, avant, admin);
        assertThat(corps(abdel, PRECEDENTES)).isEqualTo(reponse);
    }

    @Test
    void unEtudiantNeLitJamaisLAnneePasseeDUnAutre() throws Exception {
        noter(annuaire, "12", "15");
        publier(annuaire, "13.5");

        for (Utilisateur autre : List.of(hawa, zara)) {
            for (String adresse : List.of(PRECEDENTES, MES_RESULTATS)) {
                String corps = corps(autre, adresse + "?etudiantId=" + abdel.getId() + "&utilisateurId="
                        + abdel.getId() + "&soutenanceId=" + annuaire + "&anneeId=" + avant.getId());
                assertThat(corps).isEqualTo(corps(autre, adresse)).doesNotContain("Annuaire", "13.5", "Abdel");
            }
            assertThat(corps(autre, MES_RESULTATS)).isEqualTo("[]");
        }
        // Les deux membres du binôme, eux, lisent la même chose.
        assertThat(corps(fatime, MES_RESULTATS)).contains("13.5").isEqualTo(corps(abdel, MES_RESULTATS));
        for (Utilisateur u : List.of(brahim, admin, kaltouma)) {
            appeler(u, PRECEDENTES).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(PRECEDENTES)).andExpect(status().isUnauthorized());
    }

    /** Notée, validée ou sans aucune note : toutes les réponses restent identiques jusqu'à la publication. */
    @Test
    void unResultatPasseNonPublieNeDonneAucunIndice() throws Exception {
        // Le tableau de bord de l'étudiant demande un profil.
        jdbc.update("insert into profil_etudiant (utilisateur_id, matricule, filiere_id) values (?, ?, ?)",
                abdel.getId(), "RT-FICTIF-1", rt.getId());
        List<String> sansNote = reponses();
        noter(annuaire, "12", "15");
        assertThat(reponses()).as("notées").isEqualTo(sansNote);
        valider(annuaire, "13.5");
        assertThat(reponses()).as("validées").isEqualTo(sansNote);

        jdbc.update("update validation_notes set publiee_le = current_timestamp, publiee_par_id = ?", brahim.getId());
        lire(abdel, MES_RESULTATS).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].soutenanceId").value(annuaire))
                .andExpect(jsonPath("$[0].noteFinale").value(13.5))
                .andExpect(jsonPath("$[0].criteres[*].moyenne", contains(13.5, 13.5)));
        // Le tableau de bord ne parle que de l'année active : il ne change pas.
        assertThat(reponses().subList(1, 3)).isEqualTo(sansNote.subList(1, 3));
    }

    @Test
    void sansPlanningPublieOuSansSoutenanceLAnneeNApparaitPas() throws Exception {
        // Un étudiant arrivé cette année n'a aucune année précédente.
        assertThat(corps(compte("Adoum", "Moussa", Role.ETUDIANT), PRECEDENTES)).isEqualTo("[]");

        jdbc.update("update planning set publie_le = null, publie_par_id = null where annee_id = ?", avant.getId());
        assertThat(corps(abdel, PRECEDENTES)).isEqualTo("[]");
        lire(admin, de(avant)).andExpect(jsonPath("$.filieres[*].publie", contains(false, false)))
                .andExpect(jsonPath("$.filieres[1].soutenances", empty()));
    }

    @Test
    void leNombreDeRequetesNeDependPasDuNombreDeSoutenances() throws Exception {
        noter(annuaire, "12", "15");
        publier(annuaire, "13.5");
        long resultats = requetes(brahim, de(avant));
        long precedentes = requetes(abdel, PRECEDENTES);
        long mesResultats = requetes(abdel, MES_RESULTATS);

        for (int i = 0; i < 10; i++) {
            Utilisateur president = compte("President" + i, "Essai", Role.ENSEIGNANT);
            noter(PlanningsEssai.ajouter(em, annuaire,
                    projet("Projet " + i, new Groupe(avant, rt, compte("Etudiant" + i, "Essai", Role.ETUDIANT))),
                    Map.of(RoleJury.PRESIDENT, president, RoleJury.ENCADRANT, idriss)), "10", "12");
        }
        // Et un second résultat publié pour Abdel, dans une autre année.
        noter(annuaire2, "14", "16");
        publier(annuaire2, "15");

        assertThat(requetes(brahim, de(avant))).isEqualTo(resultats).isLessThan(20);
        assertThat(requetes(abdel, PRECEDENTES)).isEqualTo(precedentes).isLessThan(20);
        assertThat(requetes(abdel, MES_RESULTATS)).isEqualTo(mesResultats).isEqualTo(2);
        lire(abdel, MES_RESULTATS).andExpect(jsonPath("$[*].noteFinale", hasSize(2)));
    }

    // ---------------------------------------------------------------------------------------------

    private List<String> reponses() throws Exception {
        return List.of(corps(abdel, MES_RESULTATS), corps(abdel, PRECEDENTES),
                corps(abdel, "/api/tableau-de-bord/etudiant"));
    }

    private static String de(AnneeUniversitaire annee) {
        return RESULTATS + "?anneeId=" + annee.getId();
    }

    private static String pv(Long soutenance) {
        return "/api/soutenances/" + soutenance + "/proces-verbal";
    }

    private String corps(Utilisateur u, String adresse) throws Exception {
        return lire(u, adresse).andReturn().getResponse().getContentAsString();
    }

    private ResultActions lire(Utilisateur u, String adresse) throws Exception {
        return appeler(u, adresse).andExpect(status().isOk());
    }

    private ResultActions appeler(Utilisateur u, String adresse) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get(adresse).with(jwt()
                .jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    private long requetes(Utilisateur u, String adresse) throws Exception {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        em.flush();
        stats.setStatisticsEnabled(true);
        stats.clear();
        lire(u, adresse);
        long n = stats.getPrepareStatementCount();
        stats.setStatisticsEnabled(false);
        return n;
    }

    private AnneeUniversitaire annee(int debutDansJours) {
        LocalDate debut = Fuseau.aujourdhui().plusDays(debutDansJours);
        return garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
    }

    private void grille(Filiere filiere, AnneeUniversitaire annee) {
        garder(new GrilleEvaluation(filiere, annee, brahim,
                List.of(new LigneGrille(null, "Rapport", 60), new LigneGrille(null, "Oral", 40))));
    }

    private Long planning(Filiere filiere, AnneeUniversitaire annee, Projet projet, Utilisateur president) {
        return PlanningsEssai.avecJury(em, filiere, annee, projet, brahim,
                Map.of(RoleJury.PRESIDENT, president, RoleJury.ENCADRANT, idriss), true);
    }

    /** Chaque juré donne la même note aux deux critères : d'abord le président, puis l'encadrant. */
    private void noter(Long soutenance, String president, String encadrant) {
        em.flush();
        em.clear();
        Soutenance s = em.find(Soutenance.class, soutenance);
        List<Critere> criteres = em.createQuery("select c from Critere c where c.grille.filiere = :f"
                + " and c.grille.annee = :a", Critere.class).setParameter("f", s.getPlanning().getFiliere())
                .setParameter("a", s.getPlanning().getAnnee()).getResultList();
        s.getMembres().forEach(m -> criteres.forEach(c -> garder(new Note(m, c,
                new BigDecimal(m.getRole() == RoleJury.PRESIDENT ? president : encadrant), Instant.now()))));
        em.flush();
    }

    private void valider(Long soutenance, String note) {
        em.flush();
        jdbc.update("insert into validation_notes (soutenance_id, note_finale, validee_le, validee_par_id, active)"
                + " values (?, ?, current_timestamp, ?, true)", soutenance, new BigDecimal(note), brahim.getId());
    }

    private void publier(Long soutenance, String note) {
        valider(soutenance, note);
        jdbc.update("update validation_notes set publiee_le = current_timestamp, publiee_par_id = ?"
                + " where soutenance_id = ?", brahim.getId(), soutenance);
    }

    private Projet projet(String titre, Groupe groupe) {
        Sujet s = new Sujet(idriss, groupe.getAnnee(), new Sujet.Contenu(titre, "Une description", "Des objectifs",
                null, "Réseaux", 2, List.of(groupe.getFiliere()), List.of("Linux")));
        s.soumettre();
        s.valider(brahim);
        return garder(new Projet(garder(groupe), garder(s)));
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return garder(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
