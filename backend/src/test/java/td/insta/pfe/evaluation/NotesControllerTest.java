package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.hamcrest.Matcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-50 : chaque membre du jury note par critère, de 0 à 20 au quart de point (H-33), dès l'heure de
 * début. En RT, « Annuaire » à 8 h 00 : Kaltouma préside, Mariam est rapporteure et Idriss encadrant.
 * En IG, « Capteurs », où siège Ali et dont l'encadrante, Nour, vient d'une entreprise.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotesControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @MockitoBean
    private Clock horloge;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur ali;
    private Utilisateur nour;
    private Utilisateur abdel;
    private AnneeUniversitaire annee;
    private Filiere rt;
    private Filiere ig;
    private Projet annuaire;
    private GrilleEvaluation grille;
    private Long soutenance;
    private Long soutenanceIg;
    private LocalDate jour;

    @BeforeEach
    void preparer() {
        responsable = compte("Oumar", "Brahim", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        kaltouma = compte("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        mariam = compte("Moussa", "Mariam", Role.ENSEIGNANT);
        idriss = compte("Saleh", "Idriss", Role.ENSEIGNANT);
        ali = compte("Mahamat", "Ali", Role.ENSEIGNANT);
        nour = compte("Hissein", "Nour", Role.ENCADRANT_EXTERNE);
        abdel = compte("Mahamat", "Abdel", Role.ETUDIANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, null));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        annee = garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        em.flush();
        jdbc.update("update annee_universitaire set active = true where id = ?", annee.getId());
        em.refresh(annee);
        jour = debut.plusDays(7);
        grille = garder(new GrilleEvaluation(rt, annee, responsable,
                List.of(new LigneGrille(null, "Rapport", 60), new LigneGrille(null, "Oral", 40))));
        annuaire = projet(rt, idriss, "Annuaire", abdel);
        soutenance = PlanningsEssai.avecJury(em, rt, annee, annuaire, responsable, Map.of(RoleJury.PRESIDENT,
                kaltouma, RoleJury.RAPPORTEUR, mariam, RoleJury.ENCADRANT, idriss), true);
        soutenanceIg = PlanningsEssai.avecJury(em, ig, annee,
                projet(ig, nour, "Capteurs", compte("Ahmat", "Hawa", Role.ETUDIANT)), responsable,
                Map.of(RoleJury.EXAMINATEUR, ali), true);
        em.clear();
        heure(LocalTime.of(8, 30));
    }

    @Test
    void uneFicheSansNoteMontreDesCasesVidesEtJamaisDesZeros() throws Exception {
        lire(kaltouma).andExpect(status().isOk())
                .andExpect(jsonPath("$.projet").value("Annuaire"))
                .andExpect(jsonPath("$.etudiants", contains("Abdel Mahamat")))
                .andExpect(jsonPath("$.role").value("PRESIDENT"))
                .andExpect(jsonPath("$.heureDebut").value("08:00:00"))
                .andExpect(jsonPath("$.ouverte").value(true))
                .andExpect(jsonPath("$.criteres[*].libelle", contains("Rapport", "Oral")))
                .andExpect(jsonPath("$.criteres[*].ponderation", contains(60, 40)))
                .andExpect(jsonPath("$.criteres[*].note", contains(nullValue(), nullValue())));
    }

    @Test
    void lesNotesPartiellesSontGardeesPuisModifieesEtEffacees() throws Exception {
        noter(kaltouma, note(0, "12.25", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.criteres[*].note", contains(is(12.25), nullValue())));
        assertThat(jdbc.queryForObject("select valeur from note", BigDecimal.class)).isEqualByComparingTo("12.25");

        em.clear();
        // L'encadrant de l'INSTA note aussi : il est membre du jury.
        noter(idriss, note(0, "0", null), note(1, "20", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.criteres[*].note", contains(is(0), is(20))));

        em.clear();
        noter(kaltouma, note(0, "13", "12.250"), note(1, "9.5", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.criteres[*].note", contains(is(13), is(9.5))));

        em.clear();
        noter(kaltouma, note(0, null, "13")).andExpect(status().isOk());
        em.clear();
        lire(kaltouma).andExpect(jsonPath("$.criteres[*].note", contains(nullValue(), is(9.5))));
    }

    @Test
    void laDateDeModificationNeChangeQuePourLaNoteModifiee() throws Exception {
        noter(kaltouma, note(0, "12", null), note(1, "14", null)).andExpect(status().isOk());
        em.clear();
        Instant plusTard = heure(LocalTime.of(9, 15));
        noter(kaltouma, note(0, "12.5", "12"), note(1, "14.00", "14")).andExpect(status().isOk())
                .andExpect(jsonPath("$.criteres[0].modifieeLe").value(plusTard.toString()))
                .andExpect(jsonPath("$.criteres[1].modifieeLe")
                        .value(plusTard.minusSeconds(45 * 60).toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.25", "20.25", "12.3", "12.125", "1e9", "1e-900000"})
    void uneNoteHorsBornesOuHorsQuartDePointEstRefusee(String valeur) throws Exception {
        noter(kaltouma, note(1, "10", null), note(0, valeur, null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString(
                        "« Rapport » doit être comprise entre 0 et 20, par quarts de point")));
    }

    @Test
    void laBaseRefuseElleMemeUneNoteFausseEtLeRetraitDUnJureQuiANote() throws Exception {
        noter(kaltouma, note(0, "12", null)).andExpect(status().isOk());
        for (String faux : List.of("-0.25", "20.25", "12.30")) {
            BigDecimal valeur = new BigDecimal(faux);
            assertThatThrownBy(() -> jdbc.update("update note set valeur = ?", valeur)).as(faux)
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
        assertThatThrownBy(() -> jdbc.update("delete from membre_jury where soutenance_id = ?", soutenance))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("delete from critere"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void laSaisieSOuvreExactementALHeureDeDebutDeNDjamena() throws Exception {
        heure(LocalTime.of(7, 59, 59, 999_999_999));
        lire(kaltouma).andExpect(status().isOk()).andExpect(jsonPath("$.ouverte").value(false));
        noter(kaltouma, note(0, "12", null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("La saisie des notes s'ouvrira le")))
                .andExpect(jsonPath("$.detail").value(containsString("à 08:00 (heure de N'Djamena)")));
        assertThat(nombre()).isZero();

        em.clear();
        heure(LocalTime.of(8, 0));
        lire(kaltouma).andExpect(jsonPath("$.ouverte").value(true));
        noter(kaltouma, note(0, "12", null)).andExpect(status().isOk());

        em.clear();
        heure(LocalTime.of(8, 0, 1));
        noter(kaltouma, note(0, "13", "12")).andExpect(status().isOk());
    }

    @Test
    void deuxFenetresDuMemeJureNeSEcrasentPasSansAvertissement() throws Exception {
        noter(kaltouma, note(0, "12", null)).andExpect(status().isOk());
        em.clear();
        // La seconde fenêtre, ouverte avant, montrait encore une case vide.
        noter(kaltouma, note(0, "8", null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("« Rapport » a changé dans une autre fenêtre")));
        noter(kaltouma, note(0, null, "10")).andExpect(status().isConflict());
        em.clear();
        lire(kaltouma).andExpect(jsonPath("$.criteres[0].note").value(is(12)));
        // Un autre critère, ou la même valeur, n'écrase rien.
        noter(kaltouma, note(0, "12", null), note(1, "15", null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.criteres[*].note", contains(is(12), is(15))));
    }

    @Test
    void unJureNeVoitJamaisLesNotesDesAutres() throws Exception {
        noter(kaltouma, note(0, "19.75", null)).andExpect(status().isOk());
        em.clear();
        lire(mariam).andExpect(jsonPath("$.criteres[*].note", contains(nullValue(), nullValue())));
        assertThat(lire(mariam).andReturn().getResponse().getContentAsString()).doesNotContain("19.75");
    }

    @Test
    void personneDAutreNeLitNiNEcrit() throws Exception {
        noter(kaltouma, note(0, "12", null)).andExpect(status().isOk());
        em.clear();
        // Le juré d'une autre soutenance et le responsable de la filière, qui ne siège pas : 404.
        for (Utilisateur u : List.of(ali, responsable)) {
            lire(u).andExpect(status().isNotFound());
            noter(u, note(0, "5", "12")).andExpect(status().isNotFound());
        }
        for (Utilisateur u : List.of(abdel, nour, admin)) {
            lire(u).andExpect(status().isForbidden());
            noter(u, note(0, "5", "12")).andExpect(status().isForbidden());
        }
        // L'encadrante externe ne note pas non plus la soutenance de son propre projet (H-32).
        mockMvc.perform(get(url(soutenanceIg)).with(en(nour))).andExpect(status().isForbidden());
        mockMvc.perform(get(url(soutenance))).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select valeur from note", BigDecimal.class)).isEqualByComparingTo("12");
    }

    @ParameterizedTest
    @ValueSource(strings = {"update planning set publie_le = null, publie_par_id = null",
            "update annee_universitaire set active = null"})
    void unBrouillonOuUneAnneeInactiveNeSeNotePas(String sql) throws Exception {
        jdbc.update(sql);
        lire(kaltouma).andExpect(status().isNotFound());
        noter(kaltouma, note(0, "12", null)).andExpect(status().isNotFound());
    }

    @Test
    void sansGrilleLeJureEstInviteAContacterLeResponsable() throws Exception {
        mockMvc.perform(get(url(soutenanceIg)).with(en(ali))).andExpect(status().isOk())
                .andExpect(jsonPath("$.versionGrille").value(nullValue()))
                .andExpect(jsonPath("$.criteres", empty()));
        mockMvc.perform(put(url(soutenanceIg)).with(en(ali)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"versionGrille\":null,\"notes\":[]}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("contactez le responsable")));
    }

    @Test
    void uneGrilleChangeeOuUnCritereInconnuEstRefuse() throws Exception {
        jdbc.update("update grille_evaluation set version = version + 1");
        noter(kaltouma, note(0, "12", null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("La grille de RT a été modifiée")));
        jdbc.update("update grille_evaluation set version = version - 1");
        em.clear();
        noter(kaltouma, "{\"critereId\":0,\"valeur\":12}").andExpect(status().isBadRequest());
        noter(kaltouma, note(0, "12", null), note(0, "13", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("ou y figure deux fois")));
        noter(kaltouma, "{\"valeur\":12}").andExpect(status().isBadRequest());
    }

    @Test
    void laGrilleSeBloqueALaPremiereNoteSansDireQuiANote() throws Exception {
        grilles().andExpect(jsonPath("$.filieres[0].bloquee").value(false));
        String modification = "{\"version\":" + grille.getVersion()
                + ",\"criteres\":[{\"libelle\":\"Autre\",\"ponderation\":100}]}";
        noter(kaltouma, note(0, "19.75", null)).andExpect(status().isOk());
        em.clear();

        String corps = grilles().andExpect(jsonPath("$.filieres[0].bloquee").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("Kaltouma", "19.75");
        mockMvc.perform(get(urlGrille()).with(en(responsable))).andExpect(jsonPath("$.bloquee").value(true));
        mockMvc.perform(put(urlGrille()).with(en(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content(modification)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("Le jury a commencé à noter")));
    }

    private ResultActions grilles() throws Exception {
        return mockMvc.perform(get("/api/filieres/grilles-evaluation").with(en(responsable)))
                .andExpect(status().isOk());
    }

    private String urlGrille() {
        return "/api/filieres/" + rt.getId() + "/grille-evaluation";
    }

    private ResultActions lire(Utilisateur u) throws Exception {
        return mockMvc.perform(get(url(soutenance)).with(en(u)));
    }

    private ResultActions noter(Utilisateur u, String... notes) throws Exception {
        return mockMvc.perform(put(url(soutenance)).with(en(u)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"versionGrille\":" + grille.getVersion() + ",\"notes\":[" + String.join(",", notes)
                        + "]}"));
    }

    private String note(int rang, String valeur, String precedente) {
        return "{\"critereId\":" + grille.getCriteres().get(rang).getId() + ",\"valeur\":" + valeur
                + ",\"precedente\":" + precedente + "}";
    }

    /** Une note lue dans le JSON, qu'elle y soit écrite 12, 12.0 ou 12.00. */
    private static Matcher<Object> is(double attendue) {
        return new org.hamcrest.CustomMatcher<>(String.valueOf(attendue)) {
            @Override
            public boolean matches(Object lue) {
                return lue instanceof Number n && n.doubleValue() == attendue;
            }
        };
    }

    private static String url(Long id) {
        return "/api/soutenances/" + id + "/mes-notes";
    }

    private long nombre() {
        return jdbc.queryForObject("select count(*) from note", Long.class);
    }

    private Instant heure(LocalTime heure) {
        Instant instant = jour.atTime(heure).atZone(Fuseau.TCHAD).toInstant();
        when(horloge.instant()).thenReturn(instant);
        return instant;
    }

    private Projet projet(Filiere filiere, Utilisateur encadrant, String titre, Utilisateur etudiant) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(filiere), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return garder(new Projet(garder(new Groupe(annee, filiere, etudiant)), garder(s)));
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return garder(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }

    private static RequestPostProcessor en(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
