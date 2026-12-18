package td.insta.pfe.profil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** US-33 : chacun choisit, dans son profil, s'il reçoit aussi par e-mail les avis secondaires. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfilTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    private Utilisateur hawa;

    @BeforeEach
    void preparer() {
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
    }

    @Test
    void lesAvisSecondairesSontRecusParDefautPuisRefusables() throws Exception {
        mockMvc.perform(get("/api/profil").with(role(hawa)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Hawa"))
                .andExpect(jsonPath("$.email").value("h.ahmat@insta.example"))
                .andExpect(jsonPath("$.role").value("ENSEIGNANT"))
                .andExpect(jsonPath("$.courrielsSecondaires").value(true));

        mockMvc.perform(put("/api/profil/preferences").with(role(hawa)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courrielsSecondaires\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courrielsSecondaires").value(false));
        utilisateurs.flush();
        assertThat(utilisateurs.findById(hawa.getId()).orElseThrow().isCourrielsSecondaires()).isFalse();
    }

    @Test
    void laPreferenceEstObligatoireEtLeCompteActif() throws Exception {
        mockMvc.perform(put("/api/profil/preferences").with(role(hawa)).contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/profil")).andExpect(status().isUnauthorized());
        hawa.desactiver();
        mockMvc.perform(get("/api/profil").with(role(hawa))).andExpect(status().isUnauthorized());
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
