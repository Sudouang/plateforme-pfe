package td.insta.pfe.annee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

/** Années universitaires (US-13) : une seule active à la fois. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnneeUniversitaireTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Test
    void laPremiereAnneeDevientActiveEtLesSuivantesNon() throws Exception {
        envoyer(post("/api/admin/annees"), annee("2025-2026", "2025-10-01", "2026-07-31"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true));
        envoyer(post("/api/admin/annees"), annee("2026-2027", "2026-10-01", "2027-07-31"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/admin/annees").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].libelle").value("2026-2027"));
    }

    @Test
    void activerUneAnneeDesactiveLaPrecedente() throws Exception {
        Long premiere = creer("2025-2026", "2025-10-01", "2026-07-31");
        Long seconde = creer("2026-2027", "2026-10-01", "2027-07-31");

        mockMvc.perform(post("/api/admin/annees/" + seconde + "/activation").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        assertThat(annees.findById(premiere).orElseThrow().isActive()).isFalse();
        assertThat(annees.findAll().stream().filter(AnneeUniversitaire::isActive)).hasSize(1);
        mockMvc.perform(get("/api/annees/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.libelle").value("2026-2027"));

        // Réactiver l'année déjà active ne change rien.
        mockMvc.perform(post("/api/admin/annees/" + seconde + "/activation").with(admin()))
                .andExpect(status().isOk());
    }

    @Test
    void laBaseRefuseDeuxAnneesActives() {
        AnneeUniversitaire a = new AnneeUniversitaire("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31));
        a.activer();
        annees.saveAndFlush(a);
        AnneeUniversitaire b = new AnneeUniversitaire("2026-2027", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 7, 31));
        b.activer();
        assertThatThrownBy(() -> annees.saveAndFlush(b)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void lAnneeActiveSeLitSansConnexion() throws Exception {
        mockMvc.perform(get("/api/annees/active")).andExpect(status().isNoContent());
        creer("2025-2026", "2025-10-01", "2026-07-31");
        mockMvc.perform(get("/api/annees/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.libelle").value("2025-2026"))
                .andExpect(jsonPath("$.dateDebut").value("2025-10-01"));
    }

    @Test
    void verifieLeLibelleEtLesDates() throws Exception {
        envoyer(post("/api/admin/annees"), annee("2025-2027", "2025-10-01", "2026-07-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le libellé doit avoir la forme 2025-2026 : deux années qui se suivent."));
        envoyer(post("/api/admin/annees"), annee("2025/2026", "2025-10-01", "2026-07-31"))
                .andExpect(status().isBadRequest());
        envoyer(post("/api/admin/annees"), annee("2025-2026", "2026-07-31", "2025-10-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La date de fin doit suivre la date de début."));
        envoyer(post("/api/admin/annees"), annee("2025-2026", "2024-10-01", "2026-07-31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Pour l'année 2025-2026, les dates doivent tomber entre le 1er janvier 2025 et le 31 décembre 2026."));
        envoyer(post("/api/admin/annees"), "{\"libelle\":\"2025-2026\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void refuseLesDoublonsEtLesChevauchements() throws Exception {
        creer("2025-2026", "2025-10-01", "2026-07-31");
        envoyer(post("/api/admin/annees"), annee("2025-2026", "2025-09-01", "2026-06-30"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'année 2025-2026 existe déjà."));
        envoyer(post("/api/admin/annees"), annee("2026-2027", "2026-07-01", "2027-07-31"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ces dates chevauchent l'année 2025-2026."));
    }

    @Test
    void modifieLesDatesDUneAnnee() throws Exception {
        Long id = creer("2025-2026", "2025-10-01", "2026-07-31");
        creer("2026-2027", "2026-10-01", "2027-07-31");
        // Ses propres dates ne comptent pas comme un chevauchement.
        envoyer(put("/api/admin/annees/" + id), annee("2025-2026", "2025-11-03", "2026-09-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateDebut").value("2025-11-03"))
                .andExpect(jsonPath("$.active").value(true));
        envoyer(put("/api/admin/annees/" + id), annee("2026-2027", "2026-01-05", "2026-09-15"))
                .andExpect(status().isConflict());
        envoyer(put("/api/admin/annees/999999"), annee("2030-2031", "2030-10-01", "2031-07-31"))
                .andExpect(status().isNotFound());
    }

    @Test
    void laGestionEstReserveeALAdministrateur() throws Exception {
        mockMvc.perform(get("/api/admin/annees")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RESPONSABLE"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/annees").contentType(MediaType.APPLICATION_JSON)
                        .content(annee("2025-2026", "2025-10-01", "2026-07-31")))
                .andExpect(status().isUnauthorized());
    }

    // ---------- Outils ----------

    private Long creer(String libelle, String debut, String fin) throws Exception {
        String corps = envoyer(post("/api/admin/annees"), annee(libelle, debut, fin))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.id")).longValue();
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder requete, String json) throws Exception {
        return mockMvc.perform(requete.with(admin()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String annee(String libelle, String debut, String fin) {
        return "{\"libelle\":\"%s\",\"dateDebut\":\"%s\",\"dateFin\":\"%s\"}".formatted(libelle, debut, fin);
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"));
    }
}
