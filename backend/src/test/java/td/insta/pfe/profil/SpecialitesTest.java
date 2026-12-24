package td.insta.pfe.profil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** US-74 : un enseignant ou un responsable saisit ses spécialités dans « Mon profil » (H-19). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SpecialitesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private SpecialiteRepository specialites;

    private Utilisateur hawa;

    @BeforeEach
    void preparer() {
        hawa = compte("Ahmat", "Hawa", Role.ENSEIGNANT);
    }

    @Test
    void lEnseignantEnregistreSesSpecialitesPuisLesRetrouveDansSonProfil() throws Exception {
        mockMvc.perform(get("/api/profil").with(role(hawa)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialites").isEmpty());

        enregistrer(hawa, "[\"  Réseaux  informatiques \", \"Génie logiciel\"]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialites", contains("Génie logiciel", "Réseaux informatiques")));
        mockMvc.perform(get("/api/profil").with(role(hawa)))
                .andExpect(jsonPath("$.specialites", contains("Génie logiciel", "Réseaux informatiques")));

        // Remplacer la liste garde la nouvelle orthographe d'une spécialité déjà présente.
        enregistrer(hawa, "[\"réseaux informatiques\"]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialites", contains("réseaux informatiques")));
        assertThat(specialites.findByUtilisateurId(hawa.getId())).singleElement().satisfies(s -> {
            assertThat(s.getId()).isNotNull();
            assertThat(s.getUtilisateur().getId()).isEqualTo(hawa.getId());
            assertThat(s.getLibelle()).isEqualTo("réseaux informatiques");
        });

        enregistrer(hawa, "[]").andExpect(status().isOk()).andExpect(jsonPath("$.specialites").isEmpty());
        assertThat(specialites.findByUtilisateurId(hawa.getId())).isEmpty();
    }

    @Test
    void unResponsableSaisitAussiSesSpecialites() throws Exception {
        Utilisateur brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        enregistrer(brahim, "[\"Télécommunications\"]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialites", contains("Télécommunications")));
    }

    @Test
    void lesSaisiesInvalidesSontRefuseesSansRienChanger() throws Exception {
        enregistrer(hawa, "[\"Réseaux\"]").andExpect(status().isOk());

        enregistrer(hawa, "[\"Réseaux\", \"reseaux\"]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("« reseaux » est saisie deux fois")));
        enregistrer(hawa, "[\"   \"]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Une spécialité ne peut pas être vide."));
        enregistrer(hawa, "[\"" + "a".repeat(101) + "\"]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Une spécialité compte 100 caractères au plus."));
        String onze = IntStream.rangeClosed(1, 11).mapToObj(i -> "\"Domaine " + i + "\"")
                .collect(Collectors.joining(",", "[", "]"));
        enregistrer(hawa, onze)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Vous pouvez saisir 10 spécialités au plus."));
        mockMvc.perform(put("/api/profil/specialites").with(role(hawa)).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());

        assertThat(specialites.findByUtilisateurId(hawa.getId())).extracting(Specialite::getLibelle)
                .containsExactly("Réseaux");
    }

    @Test
    void lesAutresRolesNontNiSpecialitesNiSuggestions() throws Exception {
        for (Role r : new Role[] { Role.ADMINISTRATEUR, Role.ENCADRANT_EXTERNE, Role.ETUDIANT }) {
            Utilisateur u = compte("Essai", r.name(), r);
            mockMvc.perform(get("/api/profil").with(role(u)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.specialites").value(nullValue()));
            enregistrer(u, "[\"Réseaux\"]").andExpect(status().isForbidden());
            mockMvc.perform(get("/api/profil/specialites/suggestions").with(role(u)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/profil/specialites/suggestions")).andExpect(status().isUnauthorized());
    }

    @Test
    void lEnseignantRecoitDesSuggestions() throws Exception {
        mockMvc.perform(get("/api/profil/specialites/suggestions").with(role(hawa)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    private ResultActions enregistrer(Utilisateur u, String liste) throws Exception {
        return mockMvc.perform(put("/api/profil/specialites").with(role(u)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"specialites\":" + liste + "}"));
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
