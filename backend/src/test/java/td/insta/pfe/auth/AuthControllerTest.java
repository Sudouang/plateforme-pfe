package td.insta.pfe.auth;

import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    private static final String MOT_DE_PASSE = "MotDePasse-Test-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private PasswordEncoder encodeur;

    @BeforeEach
    void creerComptes() {
        utilisateurs.save(new Utilisateur("Mahamat", "Abdel", "etudiant@insta.td",
                encodeur.encode(MOT_DE_PASSE), Role.ETUDIANT));
        utilisateurs.save(new Utilisateur("Hassane", "Idriss", "admin@insta.td",
                encodeur.encode(MOT_DE_PASSE), Role.ADMINISTRATEUR));
        Utilisateur inactif = new Utilisateur("Saleh", "Yaya", "inactif@insta.td",
                encodeur.encode(MOT_DE_PASSE), Role.ETUDIANT);
        inactif.desactiver();
        utilisateurs.save(inactif);
    }

    @Test
    void laConnexionDelivreUnJetonEtLeProfil() throws Exception {
        mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps("Etudiant@INSTA.td", MOT_DE_PASSE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jeton", not(emptyString())))
                .andExpect(jsonPath("$.expiration").exists())
                .andExpect(jsonPath("$.utilisateur.email").value("etudiant@insta.td"))
                .andExpect(jsonPath("$.utilisateur.role").value("ETUDIANT"))
                .andExpect(jsonPath("$.utilisateur.motDePasse").doesNotExist());
    }

    @Test
    void unMauvaisMotDePasseEstRefuse() throws Exception {
        mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps("etudiant@insta.td", "faux")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(AuthController.IDENTIFIANTS_INCORRECTS));
    }

    @Test
    void unEmailInconnuDonneLeMemeMessage() throws Exception {
        mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps("personne@insta.td", MOT_DE_PASSE)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(AuthController.IDENTIFIANTS_INCORRECTS));
    }

    @Test
    void unCompteDesactiveNePeutPasSeConnecter() throws Exception {
        mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps("inactif@insta.td", MOT_DE_PASSE)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void uneDemandeIncompleteEstRejetee() throws Exception {
        mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"pas-un-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void leJetonDonneAccesAuProfil() throws Exception {
        String jeton = seConnecter("etudiant@insta.td");
        mockMvc.perform(get("/api/auth/moi").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Mahamat"));
    }

    @Test
    void unJetonFalsifieEstRefuse() throws Exception {
        String jeton = seConnecter("etudiant@insta.td");
        String falsifie = jeton.substring(0, jeton.length() - 4) + "AAAA";
        mockMvc.perform(get("/api/auth/moi").header("Authorization", "Bearer " + falsifie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unEtudiantNAccedePasAuxRoutesAdministrateur() throws Exception {
        String jeton = seConnecter("etudiant@insta.td");
        mockMvc.perform(get("/api/admin/departements").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isForbidden());
    }

    @Test
    void unAdministrateurPasseLeControleDeRole() throws Exception {
        String jeton = seConnecter("admin@insta.td");
        // La route n'existe pas encore (US-10) : 404 prouve que la sécurité a laissé passer.
        mockMvc.perform(get("/api/admin/route-inexistante").header("Authorization", "Bearer " + jeton))
                .andExpect(status().isNotFound());
    }

    private String seConnecter(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(email, MOT_DE_PASSE)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.jeton");
    }

    private static String corps(String email, String motDePasse) {
        return "{\"email\":\"" + email + "\",\"motDePasse\":\"" + motDePasse + "\"}";
    }
}
