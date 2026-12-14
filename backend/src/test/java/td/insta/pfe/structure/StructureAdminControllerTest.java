package td.insta.pfe.structure;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StructureAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    private Long enseignantId;
    private Long etudiantId;

    @BeforeEach
    void creerPersonnes() {
        enseignantId = utilisateurs.save(new Utilisateur("Brahim", "Ousmane", "o.brahim@insta.td", "x",
                Role.ENSEIGNANT)).getId();
        etudiantId = utilisateurs.save(new Utilisateur("Mahamat", "Abdel", "a.mahamat@insta.td", "x",
                Role.ETUDIANT)).getId();
    }

    @Test
    void creeUnDepartementPuisUneFiliereAvecSonResponsable() throws Exception {
        Long gi = creerDepartement(" gi ", "Génie informatique");

        envoyer(post("/api/admin/filieres"), filiere("gl", "Génie logiciel", gi, enseignantId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("GL"))
                .andExpect(jsonPath("$.departementNom").value("Génie informatique"))
                .andExpect(jsonPath("$.responsable.nom").value("Brahim"))
                .andExpect(jsonPath("$.actif").value(true));

        mockMvc.perform(get("/api/admin/departements").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("GI"))
                .andExpect(jsonPath("$[0].nombreFilieres").value(1));
    }

    @Test
    void refuseUnCodeDejaUtilise() throws Exception {
        creerDepartement("GI", "Génie informatique");
        envoyer(post("/api/admin/departements"), "{\"code\":\"gi\",\"nom\":\"Autre\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Un département porte déjà le code GI."));
    }

    @Test
    void refuseUnCodeMalForme() throws Exception {
        envoyer(post("/api/admin/departements"), "{\"code\":\"G I\",\"nom\":\"Génie informatique\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void modifieUneFiliereSansChangerSonCode() throws Exception {
        Long gi = creerDepartement("GI", "Génie informatique");
        Long gl = creerFiliere("GL", "Génie logiciel", gi, null);

        envoyer(put("/api/admin/filieres/" + gl), filiere("GL", "Génie logiciel et SI", gi, enseignantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Génie logiciel et SI"))
                .andExpect(jsonPath("$.responsable.id").value(enseignantId));
    }

    @Test
    void unEtudiantNePeutPasEtreResponsable() throws Exception {
        Long gi = creerDepartement("GI", "Génie informatique");
        envoyer(post("/api/admin/filieres"), filiere("GL", "Génie logiciel", gi, etudiantId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le responsable doit être un enseignant actif."));
    }

    @Test
    void desactiverUnDepartementDesactiveSesFilieres() throws Exception {
        Long gi = creerDepartement("GI", "Génie informatique");
        Long gl = creerFiliere("GL", "Génie logiciel", gi, null);

        envoyer(patch("/api/admin/departements/" + gi + "/activation"), "{\"actif\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));

        mockMvc.perform(get("/api/admin/filieres").param("departementId", gi.toString()).with(admin()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].actif").value(false));

        // Une filière ne se réactive pas tant que son département est désactivé.
        envoyer(patch("/api/admin/filieres/" + gl + "/activation"), "{\"actif\":true}")
                .andExpect(status().isConflict());
        // Et on ne crée pas de filière dans un département désactivé.
        envoyer(post("/api/admin/filieres"), filiere("RT", "Réseaux", gi, null))
                .andExpect(status().isConflict());
    }

    @Test
    void listeLesResponsablesPossibles() throws Exception {
        mockMvc.perform(get("/api/admin/responsables-possibles").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].email").value("o.brahim@insta.td"));
    }

    @Test
    void uneFiliereInconnueRepond404() throws Exception {
        envoyer(patch("/api/admin/filieres/999999/activation"), "{\"actif\":false}")
                .andExpect(status().isNotFound());
    }

    @Test
    void unEnseignantNAccedePasALAdministration() throws Exception {
        mockMvc.perform(get("/api/admin/departements")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ENSEIGNANT"))))
                .andExpect(status().isForbidden());
    }

    // ---------- Outils ----------

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"));
    }

    private org.springframework.test.web.servlet.ResultActions envoyer(MockHttpServletRequestBuilder requete,
            String corps) throws Exception {
        return mockMvc.perform(requete.with(admin()).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private Long creerDepartement(String code, String nom) throws Exception {
        String reponse = envoyer(post("/api/admin/departements"),
                "{\"code\":\"" + code + "\",\"nom\":\"" + nom + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private Long creerFiliere(String code, String nom, Long departementId, Long responsableId) throws Exception {
        String reponse = envoyer(post("/api/admin/filieres"), filiere(code, nom, departementId, responsableId))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private static String filiere(String code, String nom, Long departementId, Long responsableId) {
        return "{\"code\":\"" + code + "\",\"nom\":\"" + nom + "\",\"niveau\":\"LICENCE\",\"departementId\":"
                + departementId + ",\"responsableId\":" + responsableId + "}";
    }
}
