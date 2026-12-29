package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-49 : le responsable de la filière, ou l'administrateur, configure la grille d'évaluation de
 * l'année active ; la somme des pondérations doit être de 100 %. Critères inventés (H-31).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GrilleEvaluationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private AnneeService annees;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Filiere rt;
    private Filiere gl;

    @BeforeEach
    void preparer() {
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        responsable = compte("Oumar", "Brahim", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        annees.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut, debut.plusDays(300)));
    }

    @Test
    void uneFiliereSansGrilleNeRecoitAucunCriterePropose() throws Exception {
        mockMvc.perform(get(url(rt)).with(en(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("RT"))
                .andExpect(jsonPath("$.version").value(nullValue()))
                .andExpect(jsonPath("$.modifieePar").value(nullValue()))
                .andExpect(jsonPath("$.criteres", empty()));
    }

    @Test
    void enregistreLaGrilleDansLOrdreEtLaRelit() throws Exception {
        enregistrer(null, critere(null, "  Travail   réalisé ", "60"), critere(null, "Rapport", "40"))
                .andExpect(status().isOk());
        em.clear();
        mockMvc.perform(get(url(rt)).with(en(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criteres[*].libelle", contains("Travail réalisé", "Rapport")))
                .andExpect(jsonPath("$.criteres[*].ponderation", contains(60, 40)))
                .andExpect(jsonPath("$.modifieePar").value("Brahim Oumar"));
    }

    @Test
    void leResponsableVoitSesFilieresEtLAdministrateurToutes() throws Exception {
        enregistrer(null, critere(null, "Rapport", "100")).andExpect(status().isOk());
        mockMvc.perform(get("/api/filieres/grilles-evaluation").with(en(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].criteres[0].libelle").value("Rapport"));
        mockMvc.perform(get("/api/filieres/grilles-evaluation").with(en(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[*].code", contains("GL", "RT")))
                .andExpect(jsonPath("$.filieres[0].criteres", empty()));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "55|Le total des pondérations est de 95 % au lieu de 100 % : il manque 5 %.",
            "65|Le total des pondérations est de 105 % au lieu de 100 % : il y a 5 % de trop."})
    void refuseUnTotalDifferentDe100(String premiere, String message) throws Exception {
        refuse(message, critere(null, "Travail", premiere), critere(null, "Rapport", "40"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "101", "-5", "12.5", "null", "1e30"})
    void refuseUnePonderationQuiNestPasUnEntierDe1A100(String ponderation) throws Exception {
        refuse("La pondération du critère « Rapport » doit être un nombre entier de 1 à 100.",
                critere(null, "Rapport", ponderation));
    }

    @ParameterizedTest
    @ValueSource(strings = {"QUALITÉ DU RAPPORT", "  qualité   du rapport ", "Qualité\u00A0du rapport"})
    void refuseDeuxLibellesQuiNeDifferentQueParLaCasseOuLesEspaces(String second) throws Exception {
        refuse("Deux critères portent le libellé", critere(null, "Qualité du rapport", "50"),
                critere(null, second, "50"));
    }

    @Test
    void refuseUneGrilleVideUnLibelleVideOuTropLong() throws Exception {
        refuse("Ajoutez au moins un critère");
        refuse("Le critère n° 2 n'a pas de libellé.", critere(null, "Rapport", "50"), critere(null, " ", "50"));
        refuse("Le libellé du critère n° 1 dépasse 100 caractères.", critere(null, "x".repeat(101), "100"));
        enregistrer(null, critere(null, "x".repeat(100), "100")).andExpect(status().isOk());
    }

    @Test
    void laModificationGardeLIdentifiantDesCriteresQuiRestent() throws Exception {
        String avant = corps(enregistrer(null, critere(null, "Rapport", "50"), critere(null, "Oral", "30"),
                critere(null, "Questions", "20")));
        // « Rapport » et « Oral » échangent leurs libellés ; « Questions » est retiré puis recréé.
        String apres = corps(enregistrer(version(avant), critere(null, "questions", "10"),
                critere(id(avant, 1), "Rapport", "50"), critere(id(avant, 0), "Oral", "40")));
        assertThat(id(apres, 1)).isEqualTo(id(avant, 1));
        assertThat(id(apres, 2)).isEqualTo(id(avant, 0));
        assertThat(id(apres, 0)).isNotIn(id(avant, 0), id(avant, 1), id(avant, 2));
        em.clear();
        mockMvc.perform(get(url(rt)).with(en(responsable)))
                .andExpect(jsonPath("$.criteres[*].libelle", contains("questions", "Rapport", "Oral")))
                .andExpect(jsonPath("$.criteres[*].ponderation", contains(10, 50, 40)))
                .andExpect(jsonPath("$.version").value(version(apres).intValue()));
        assertThat(jdbc.queryForObject("select count(*) from critere", Long.class)).isEqualTo(3);
        assertThat(jdbc.queryForList("select libelle_normalise from critere order by ordre", String.class))
                .containsExactly("questions", "rapport", "oral");
    }

    @Test
    void uneVersionPerimeeEstRefuseeAvecUneExplication() throws Exception {
        String premiere = corps(enregistrer(null, critere(null, "Rapport", "100")));
        // Même un changement qui ne touche que les critères fait avancer la version de la grille.
        String seconde = corps(enregistrer(version(premiere), critere(id(premiere, 0), "Mémoire", "100")));
        assertThat(version(seconde)).isGreaterThan(version(premiere));
        for (Long perimee : new Long[] {null, version(premiere)}) {
            enregistrer(perimee, critere(null, "Oral", "100"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(containsString("rechargez-la")));
        }
        mockMvc.perform(get(url(rt)).with(en(responsable)))
                .andExpect(jsonPath("$.criteres[*].libelle", contains("Mémoire")));
    }

    @Test
    void refuseUnCritereInconnuOuEnvoyeDeuxFois() throws Exception {
        String grille = corps(enregistrer(null, critere(null, "Rapport", "100")));
        Long id = id(grille, 0);
        for (Long second : List.of(id, id + 1000)) {
            enregistrer(version(grille), critere(id, "Rapport", "50"), critere(second, "Oral", "50"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("ne fait pas partie de cette grille")));
        }
    }

    @Test
    void laGrilleDUneAnneeNEstPasCelleDeLaSuivante() throws Exception {
        enregistrer(null, critere(null, "Rapport", "100")).andExpect(status().isOk());
        em.flush();
        jdbc.update("update annee_universitaire set active = null");
        jdbc.update("insert into annee_universitaire (libelle, date_debut, date_fin, active)"
                + " values ('2095-2096', '2095-10-01', '2096-07-31', true)");
        em.clear();
        mockMvc.perform(get(url(rt)).with(en(responsable))).andExpect(jsonPath("$.criteres", empty()));
        enregistrer(null, critere(null, "Oral", "100")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from grille_evaluation", Long.class)).isEqualTo(2);
    }

    @Test
    void uneFiliereHorsPerimetreEstIntrouvable() throws Exception {
        mockMvc.perform(get(url(gl)).with(en(responsable))).andExpect(status().isNotFound());
        mockMvc.perform(put(url(gl)).with(en(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content(demande(null, critere(null, "Rapport", "100")))).andExpect(status().isNotFound());
        mockMvc.perform(put(url(gl)).with(en(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(demande(null, critere(null, "Rapport", "100")))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ETUDIANT", "ENSEIGNANT", "ENCADRANT_EXTERNE"})
    void lesAutresRolesNYOntPasAcces(Role role) throws Exception {
        Utilisateur autre = compte("Ahmat", "Hawa", role);
        mockMvc.perform(get(url(rt)).with(en(autre))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/filieres/grilles-evaluation").with(en(autre))).andExpect(status().isForbidden());
        mockMvc.perform(put(url(rt)).with(en(autre)).contentType(MediaType.APPLICATION_JSON)
                .content(demande(null, critere(null, "Rapport", "100")))).andExpect(status().isForbidden());
        // La liste des filières reste ouverte à tous (formulaire de sujet, catalogue).
        mockMvc.perform(get("/api/filieres").with(en(autre))).andExpect(status().isOk());
    }

    @Test
    void sansAnneeActiveOuSansListeLaDemandeEstRefusee() throws Exception {
        mockMvc.perform(put(url(rt)).with(en(responsable)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        jdbc.update("update annee_universitaire set active = null");
        em.clear();
        mockMvc.perform(get(url(rt)).with(en(responsable))).andExpect(status().isConflict());
    }

    @Test
    void laBaseRefuseElleMemeUnePonderationHorsBornesEtUnLibelleEnDouble() throws Exception {
        enregistrer(null, critere(null, "Rapport", "100")).andExpect(status().isOk());
        Long grille = jdbc.queryForObject("select id from grille_evaluation", Long.class);
        String sql = "insert into critere (grille_id, libelle, libelle_normalise, ponderation, ordre)"
                + " values (?, 'Essai', ?, ?, 2)";
        assertThatThrownBy(() -> jdbc.update(sql, grille, "oral", 101))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(sql, grille, "rapport", 10))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void refuse(String message, String... criteres) throws Exception {
        enregistrer(null, criteres).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString(message)));
        assertThat(jdbc.queryForObject("select count(*) from grille_evaluation", Long.class)).isZero();
    }

    private ResultActions enregistrer(Long version, String... criteres) throws Exception {
        return mockMvc.perform(put(url(rt)).with(en(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content(demande(version, criteres)));
    }

    private static String demande(Long version, String... criteres) {
        return "{\"version\":" + version + ",\"criteres\":[" + String.join(",", criteres) + "]}";
    }

    private static String critere(Long id, String libelle, String ponderation) {
        return "{\"id\":" + id + ",\"libelle\":\"" + libelle + "\",\"ponderation\":" + ponderation + "}";
    }

    private static String corps(ResultActions reponse) throws Exception {
        return reponse.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static Long version(String grille) {
        return JsonPath.<Number>read(grille, "$.version").longValue();
    }

    private static Long id(String grille, int rang) {
        return JsonPath.<Number>read(grille, "$.criteres[" + rang + "].id").longValue();
    }

    private static String url(Filiere f) {
        return "/api/filieres/" + f.getId() + "/grille-evaluation";
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private static RequestPostProcessor en(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
