package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SujetControllerTest {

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
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private Long enseignantId;
    private Long collegueId;
    private Long gl;
    private Long rt;

    @BeforeEach
    void preparer() {
        enseignantId = personne("Brahim", "o.brahim@insta.td", Role.ENSEIGNANT);
        collegueId = personne("Haroun", "k.haroun@insta.td", Role.RESPONSABLE);
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null)).getId();
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null)).getId();
    }

    @Test
    void unEnseignantProposeUnSujetEnBrouillonSurLAnneeActive() throws Exception {
        ouvrirAnnee();
        proposer(enseignant(), sujet("  Plateforme de gestion des PFE  ", "[" + rt + "," + gl + "]",
                "[\" Angular \", \"Spring  Boot\", \"angular\"]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.titre").value("Plateforme de gestion des PFE"))
                .andExpect(jsonPath("$.statut").value("BROUILLON"))
                .andExpect(jsonPath("$.annee").value("2025-2026"))
                .andExpect(jsonPath("$.nbEtudiants").value(2))
                .andExpect(jsonPath("$.prerequis").doesNotExist())
                .andExpect(jsonPath("$.technologies", contains("Angular", "Spring Boot")))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL", "RT")))
                .andExpect(jsonPath("$.auteur.nom").value("Brahim"));
    }

    @Test
    void unResponsableDeFiliereProposeAussiDesSujets() throws Exception {
        ouvrirAnnee();
        proposer(responsable(), sujet("Supervision réseau", "[" + rt + "]", "[]"))
                .andExpect(status().isCreated());
    }

    @Test
    void lesAutresRolesNePeuventPasProposer() throws Exception {
        ouvrirAnnee();
        String corps = sujet("Sujet", "[" + gl + "]", "[]");
        proposer(role("ETUDIANT", enseignantId), corps).andExpect(status().isForbidden());
        proposer(role("ADMINISTRATEUR", enseignantId), corps).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/sujets").contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refuseSansAnneeActive() throws Exception {
        proposer(enseignant(), sujet("Sujet", "[" + gl + "]", "[]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Aucune année universitaire n'est active : l'administrateur doit d'abord en ouvrir une."));
    }

    @Test
    void refuseUneFiliereInconnueOuInactive() throws Exception {
        ouvrirAnnee();
        proposer(enseignant(), sujet("Sujet", "[" + gl + ",999999]", "[]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Une des filières choisies n'existe pas."));

        desactiver(rt);
        proposer(enseignant(), sujet("Sujet", "[" + rt + "]", "[]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La filière RT n'est plus active."));
    }

    @Test
    void verifieLesChampsObligatoiresEtLeNombreDEtudiants() throws Exception {
        ouvrirAnnee();
        proposer(enseignant(), sujet("", "[" + gl + "]", "[]")).andExpect(status().isBadRequest());
        proposer(enseignant(), sujet("Sujet", "[]", "[]")).andExpect(status().isBadRequest());
        proposer(enseignant(), sujet("Sujet", "[" + gl + "]", "[]").replace("\"nbEtudiants\":2",
                "\"nbEtudiants\":3")).andExpect(status().isBadRequest());
        proposer(enseignant(), sujet("Sujet", "[" + gl + "]",
                "[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\",\"j\",\"k\"]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reprendLEcritureDUnDomaineDejaEmploye() throws Exception {
        ouvrirAnnee();
        proposer(enseignant(), sujet("Premier", "[" + gl + "]", "[]")).andExpect(status().isCreated());
        proposer(responsable(), sujet("Second", "[" + gl + "]", "[]").replace("Génie logiciel",
                "  génie   LOGICIEL "))
                .andExpect(jsonPath("$.domaine").value("Génie logiciel"));

        mockMvc.perform(get("/api/sujets/domaines").with(enseignant()))
                .andExpect(jsonPath("$", contains("Génie logiciel")));
    }

    @Test
    void chacunNeVoitQueSesPropresSujets() throws Exception {
        ouvrirAnnee();
        Long mien = id(proposer(enseignant(), sujet("Le mien", "[" + gl + "]", "[]")));
        Long autre = id(proposer(responsable(), sujet("Celui du collègue", "[" + gl + "]", "[]")));

        mockMvc.perform(get("/api/sujets/mes-sujets").with(enseignant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].titre").value("Le mien"))
                .andExpect(jsonPath("$[0].filieres[0].code").value("GL"));

        mockMvc.perform(get("/api/sujets/" + mien).with(enseignant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Une description"));
        mockMvc.perform(get("/api/sujets/" + autre).with(enseignant()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sujets/mes-sujets").with(role("ETUDIANT", enseignantId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listeLesFilieresActivesAToutUtilisateurConnecte() throws Exception {
        desactiver(rt);
        mockMvc.perform(get("/api/filieres").with(role("ETUDIANT", enseignantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("GL")))
                .andExpect(jsonPath("$[0].departementNom").value("Génie informatique"));
        mockMvc.perform(get("/api/filieres")).andExpect(status().isUnauthorized());
    }

    @Test
    void nettoieLesEspacesSansExpressionReguliere() {
        assertThat(SujetService.espaces("  Spring \t  Boot  ")).isEqualTo("Spring Boot");
        assertThat(SujetService.technologies(null)).isEmpty();
    }

    // ---------- Outils ----------

    /** Écrit en SQL, puis vide le cache d'Hibernate pour qu'il relise la filière. */
    private void desactiver(Long filiereId) {
        em.flush();
        jdbc.update("update filiere set actif = false where id = ?", filiereId);
        em.clear();
    }

    private void ouvrirAnnee() {
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
    }

    private Long personne(String nom, String email, Role role) {
        return utilisateurs.save(new Utilisateur(nom, "Test", email, "x", role)).getId();
    }

    private static String sujet(String titre, String filiereIds, String technologies) {
        return """
                {"titre":"%s","description":"Une description","objectifs":"Des objectifs","prerequis":"  ",
                 "domaine":"Génie logiciel","nbEtudiants":2,"filiereIds":%s,"technologies":%s}
                """.formatted(titre, filiereIds, technologies);
    }

    private ResultActions proposer(RequestPostProcessor qui, String corps) throws Exception {
        return mockMvc.perform(post("/api/sujets").with(qui).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static Long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private RequestPostProcessor enseignant() {
        return role("ENSEIGNANT", enseignantId);
    }

    private RequestPostProcessor responsable() {
        return role("RESPONSABLE", collegueId);
    }

    private static RequestPostProcessor role(String role, Long sujetJwt) {
        return jwt().jwt(j -> j.subject(sujetJwt.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
