package td.insta.pfe.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Les e-mails partent en arrière-plan : les vérifications attendent (timeout / after).
 * Pas de @Transactional ici : les e-mails ne partent qu'après la validation de la
 * transaction, ce qu'un test annulé à la fin ne ferait jamais. La base est vidée après
 * chaque test.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MotDePasseControllerTest {

    private static final Pattern LIEN = Pattern.compile("http://pfe\\.test/mot-de-passe/nouveau\\?jeton=(\\S+)");
    private static final String NOUVEAU = "NouveauMotDePasse2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private JetonMotDePasseRepository jetons;

    @Autowired
    private PasswordEncoder encodeur;

    @MockitoBean
    private JavaMailSender expediteur;

    private Utilisateur etudiant;

    @BeforeEach
    void creerCompte() {
        etudiant = utilisateurs.save(new Utilisateur("Mahamat", "Abdel", "abdel@insta.td",
                encodeur.encode("AncienMotDePasse1"), Role.ETUDIANT));
    }

    @AfterEach
    void viderBase() {
        jetons.deleteAll();
        utilisateurs.deleteAll();
    }

    @Test
    void unEmailInconnuRecoitLaMemeReponseSansEnvoi() throws Exception {
        demander("personne@insta.td").andExpect(status().isAccepted());
        verify(expediteur, after(500).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void parcoursCompletDuMotDePasseOublie() throws Exception {
        demander("Abdel@INSTA.td").andExpect(status().isAccepted());

        SimpleMailMessage message = dernierMessage();
        assertThat(message.getTo()).containsExactly("abdel@insta.td");
        assertThat(message.getSubject()).contains("Réinitialisation");
        assertThat(message.getText()).contains("Bonjour Abdel").contains("valable 1 heure");
        String jeton = jetonDe(message);

        definir(jeton, NOUVEAU).andExpect(status().isNoContent());
        assertThat(encodeur.matches(NOUVEAU, utilisateurs.findById(etudiant.getId()).orElseThrow()
                .getMotDePasse())).isTrue();

        // La connexion fonctionne avec le nouveau mot de passe…
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"abdel@insta.td\",\"motDePasse\":\"" + NOUVEAU + "\"}"))
                .andExpect(status().isOk());
        // …et le lien ne resservira pas.
        definir(jeton, "EncoreUnAutre2026").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(MotDePasseService.LIEN_INVALIDE));
    }

    @Test
    void unMotDePasseTropFaibleEstRefuse() throws Exception {
        demander("abdel@insta.td");
        definir(jetonDe(dernierMessage()), "court1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Le mot de passe doit contenir au moins 10 caractères, dont une lettre et un chiffre."));
        definir(jetonDe(dernierMessage()), "sansaucunchiffre").andExpect(status().isBadRequest());
    }

    @Test
    void unLienExpireEstRefuse() throws Exception {
        jetons.save(new JetonMotDePasse(etudiant, MotDePasseService.empreinte("jeton-expire"),
                JetonMotDePasse.Type.REINITIALISATION, Instant.now().minusSeconds(1)));
        definir("jeton-expire", NOUVEAU).andExpect(status().isBadRequest());
    }

    @Test
    void unJetonInventeEstRefuse() throws Exception {
        definir("nimporte-quoi", NOUVEAU).andExpect(status().isBadRequest());
    }

    @Test
    void uneNouvelleDemandeAnnuleLeLienPrecedent() throws Exception {
        demander("abdel@insta.td");
        String premier = jetonDe(dernierMessage());
        clearInvocations(expediteur);
        demander("abdel@insta.td");
        String second = jetonDe(dernierMessage());

        definir(premier, NOUVEAU).andExpect(status().isBadRequest());
        definir(second, NOUVEAU).andExpect(status().isNoContent());
    }

    @Test
    void unCompteDesactiveNeRecoitRien() throws Exception {
        etudiant.desactiver();
        utilisateurs.save(etudiant);
        demander("abdel@insta.td").andExpect(status().isAccepted());
        verify(expediteur, after(500).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void lesRoutesSontAccessiblesSansConnexion() throws Exception {
        demander("abdel@insta.td").andExpect(status().isAccepted());
        verify(expediteur, timeout(5000).times(1)).send(any(SimpleMailMessage.class));
    }

    // ---------- Outils ----------

    private ResultActions demander(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/mot-de-passe-oublie").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    private ResultActions definir(String jeton, String motDePasse) throws Exception {
        return mockMvc.perform(post("/api/auth/mot-de-passe").contentType(MediaType.APPLICATION_JSON)
                .content("{\"jeton\":\"" + jeton + "\",\"motDePasse\":\"" + motDePasse + "\"}"));
    }

    private SimpleMailMessage dernierMessage() {
        ArgumentCaptor<SimpleMailMessage> capteur = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(expediteur, timeout(5000).atLeastOnce()).send(capteur.capture());
        List<SimpleMailMessage> tous = capteur.getAllValues();
        return tous.get(tous.size() - 1);
    }

    private static String jetonDe(SimpleMailMessage message) {
        Matcher m = LIEN.matcher(message.getText());
        assertThat(m.find()).as("lien présent dans l'e-mail").isTrue();
        return m.group(1);
    }
}
