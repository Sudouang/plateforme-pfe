package td.insta.pfe.soutenance;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

/** Gestion des salles de soutenance par l'administrateur (US-38). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SalleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void creeUneSalleEtLaListeParNom() throws Exception {
        envoyer(post("/api/admin/salles"), salle("  Salle B ", 40, " Vidéoprojecteur "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nom").value("Salle B"))
                .andExpect(jsonPath("$.capacite").value(40))
                .andExpect(jsonPath("$.equipement").value("Vidéoprojecteur"))
                .andExpect(jsonPath("$.actif").value(true));
        creer("Salle A", 30, null);

        mockMvc.perform(get("/api/admin/salles").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nom", contains("Salle A", "Salle B")));
    }

    @Test
    void lEquipementEstFacultatif() throws Exception {
        envoyer(post("/api/admin/salles"), salle("Salle A", 30, "   "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.equipement").value(nullValue()));
    }

    @Test
    void modifieUneSalle() throws Exception {
        Long id = creer("Salle A", 30, null);

        envoyer(put("/api/admin/salles/" + id), salle("Salle A1", 45, "Tableau blanc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Salle A1"))
                .andExpect(jsonPath("$.capacite").value(45))
                .andExpect(jsonPath("$.equipement").value("Tableau blanc"));
    }

    @Test
    void garderSonPropreNomNEstPasUnConflit() throws Exception {
        Long id = creer("Salle A", 30, null);
        envoyer(put("/api/admin/salles/" + id), salle("salle a", 35, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("salle a"));
    }

    @Test
    void refuseUnNomDejaPrisSansTenirCompteDesMajuscules() throws Exception {
        creer("Salle A", 30, null);
        envoyer(post("/api/admin/salles"), salle("SALLE A", 20, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une salle porte déjà le nom « SALLE A »."));

        Long b = creer("Salle B", 30, null);
        envoyer(put("/api/admin/salles/" + b), salle("salle a", 30, null))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -5, 1001})
    void refuseUneCapaciteHorsLimites(int capacite) throws Exception {
        envoyer(post("/api/admin/salles"), salle("Salle A", capacite, null))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refuseUnNomVideOuUneCapaciteAbsente() throws Exception {
        envoyer(post("/api/admin/salles"), "{\"nom\":\" \",\"capacite\":30}")
                .andExpect(status().isBadRequest());
        envoyer(post("/api/admin/salles"), "{\"nom\":\"Salle A\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void desactivePuisReactiveUneSalle() throws Exception {
        Long id = creer("Salle A", 30, null);

        envoyer(patch("/api/admin/salles/" + id + "/activation"), "{\"actif\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));
        // Une salle désactivée reste dans la liste : rien n'est supprimé (hypothèse H-03).
        mockMvc.perform(get("/api/admin/salles").with(admin()))
                .andExpect(jsonPath("$[0].actif").value(false));

        envoyer(patch("/api/admin/salles/" + id + "/activation"), "{\"actif\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(true));
    }

    @Test
    void repond404PourUneSalleInconnue() throws Exception {
        envoyer(put("/api/admin/salles/999999"), salle("Salle A", 30, null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Salle introuvable."));
        envoyer(patch("/api/admin/salles/999999/activation"), "{\"actif\":false}")
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ENSEIGNANT", "ROLE_RESPONSABLE", "ROLE_ETUDIANT", "ROLE_ENCADRANT_EXTERNE"})
    void reserveALAdministrateur(String role) throws Exception {
        mockMvc.perform(get("/api/admin/salles").with(jwt().authorities(new SimpleGrantedAuthority(role))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/salles").with(jwt().authorities(new SimpleGrantedAuthority(role)))
                        .contentType(MediaType.APPLICATION_JSON).content(salle("Salle A", 30, null)))
                .andExpect(status().isForbidden());
    }

    @Test
    void refuseUnAppelSansJeton() throws Exception {
        mockMvc.perform(get("/api/admin/salles")).andExpect(status().isUnauthorized());
    }

    // ---------- Outils ----------

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"));
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder requete, String corps) throws Exception {
        return mockMvc.perform(requete.with(admin()).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private Long creer(String nom, int capacite, String equipement) throws Exception {
        String reponse = envoyer(post("/api/admin/salles"), salle(nom, capacite, equipement))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private static String salle(String nom, int capacite, String equipement) {
        return "{\"nom\":\"" + nom + "\",\"capacite\":" + capacite + ",\"equipement\":"
                + (equipement == null ? "null" : "\"" + equipement + "\"") + "}";
    }
}
