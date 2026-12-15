package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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

/** US-15 : modifier ou retirer un sujet tant qu'il n'est pas validé. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SujetModificationTest {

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

    private Long auteurId;
    private Long collegueId;
    private Long gl;
    private Long rt;
    private Long sujetId;

    @BeforeEach
    void preparer() throws Exception {
        auteurId = utilisateurs.save(new Utilisateur("Brahim", "Ousmane", "o.brahim@insta.td", "x",
                Role.ENSEIGNANT)).getId();
        collegueId = utilisateurs.save(new Utilisateur("Haroun", "Khalil", "k.haroun@insta.td", "x",
                Role.ENSEIGNANT)).getId();
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null)).getId();
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null)).getId();
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
        String corps = sujet("Premier titre", gl, "[\"Java\"]");
        String reponse = envoyer(post("/api/sujets"), auteur(), corps).andReturn().getResponse()
                .getContentAsString();
        sujetId = ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    @Test
    void lAuteurCorrigeSonBrouillon() throws Exception {
        envoyer(put("/api/sujets/" + sujetId), auteur(), sujet("Titre corrigé", rt, "[\"Kotlin\",\"Java\"]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Titre corrigé"))
                .andExpect(jsonPath("$.statut").value("BROUILLON"))
                .andExpect(jsonPath("$.modifiable").value(true))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.technologies", contains("Kotlin", "Java")));

        em.flush();
        em.clear();
        assertThat(jdbc.queryForList("select technologie from sujet_technologie where sujet_id = ? order by rang",
                String.class, sujetId)).containsExactly("Kotlin", "Java");
    }

    @Test
    void corrigerUnSujetRefuseLeRemetEnBrouillonEtGardeLeMotif() throws Exception {
        changerStatut("REFUSE", "Objectifs trop vagues.");
        envoyer(put("/api/sujets/" + sujetId), auteur(), sujet("Objectifs précisés", gl, "[]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("BROUILLON"))
                .andExpect(jsonPath("$.motifRefus").value("Objectifs trop vagues."));
    }

    @Test
    void unSujetValideOuSoumisNeSeModifiePlusNiNeSeRetire() throws Exception {
        changerStatut("VALIDE", null);
        envoyer(put("/api/sujets/" + sujetId), auteur(), sujet("Autre", gl, "[]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce sujet a été validé : il ne peut plus être modifié ni retiré."));
        mockMvc.perform(delete("/api/sujets/" + sujetId).with(auteur()))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/sujets/" + sujetId).with(auteur()))
                .andExpect(jsonPath("$.modifiable").value(false));

        changerStatut("SOUMIS", null);
        envoyer(put("/api/sujets/" + sujetId), auteur(), sujet("Autre", gl, "[]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce sujet attend la décision du responsable de filière : "
                        + "il ne peut pas être modifié pour l'instant."));
    }

    @Test
    void lAuteurRetireSonBrouillon() throws Exception {
        mockMvc.perform(delete("/api/sujets/" + sujetId).with(auteur())).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/sujets/" + sujetId).with(auteur())).andExpect(status().isNotFound());
        em.flush();
        assertThat(jdbc.queryForObject("select count(*) from sujet_technologie", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from sujet_filiere", Integer.class)).isZero();
    }

    @Test
    void personneNeToucheAuSujetDUnAutre() throws Exception {
        envoyer(put("/api/sujets/" + sujetId), collegue(), sujet("Pris", gl, "[]"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/sujets/" + sujetId).with(collegue())).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/sujets/" + sujetId).with(role("ETUDIANT", auteurId)))
                .andExpect(status().isForbidden());
        envoyer(put("/api/sujets/" + sujetId), role("ADMINISTRATEUR", auteurId), sujet("Pris", gl, "[]"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/sujets/999999").with(auteur())).andExpect(status().isNotFound());
    }

    @Test
    void laModificationRespecteLesMemesRegles() throws Exception {
        envoyer(put("/api/sujets/" + sujetId), auteur(), sujet("", gl, "[]")).andExpect(status().isBadRequest());
        envoyer(put("/api/sujets/" + sujetId), auteur(), sujet("Titre", 999999L, "[]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lEntiteRefuseUneModificationHorsBrouillon() {
        changerStatut("AFFECTE", null);
        Sujet verrouille = em.find(Sujet.class, sujetId);
        Sujet.Contenu contenu = new Sujet.Contenu("T", "D", "O", null, "Domaine", 1, List.of(), List.of());
        assertThat(verrouille.isModifiable()).isFalse();
        assertThatThrownBy(() -> verrouille.modifier(contenu)).isInstanceOf(IllegalStateException.class);
    }

    // ---------- Outils ----------

    private void changerStatut(String statut, String motif) {
        em.flush();
        jdbc.update("update sujet set statut = ?, motif_refus = ? where id = ?", statut, motif, sujetId);
        em.clear();
    }

    private static String sujet(String titre, Long filiereId, String technologies) {
        return """
                {"titre":"%s","description":"Une description","objectifs":"Des objectifs",
                 "domaine":"Génie logiciel","nbEtudiants":1,"filiereIds":[%d],"technologies":%s}
                """.formatted(titre, filiereId, technologies);
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder requete, RequestPostProcessor qui, String corps)
            throws Exception {
        return mockMvc.perform(requete.with(qui).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private RequestPostProcessor auteur() {
        return role("ENSEIGNANT", auteurId);
    }

    private RequestPostProcessor collegue() {
        return role("ENSEIGNANT", collegueId);
    }

    private static RequestPostProcessor role(String role, Long id) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
