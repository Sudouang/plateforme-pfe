package td.insta.pfe.auth;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** Connexion par e-mail et mot de passe (US-08, BF-25). */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String IDENTIFIANTS_INCORRECTS = "E-mail ou mot de passe incorrect.";

    /**
     * Empreinte BCrypt d'un mot de passe quelconque : comparée quand l'e-mail est inconnu,
     * pour que la réponse prenne le même temps et ne révèle pas quels comptes existent.
     */
    private final String empreinteFactice;

    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder encodeur;
    private final JetonService jetons;

    public AuthController(UtilisateurRepository utilisateurs, PasswordEncoder encodeur, JetonService jetons) {
        this.utilisateurs = utilisateurs;
        this.encodeur = encodeur;
        this.jetons = jetons;
        this.empreinteFactice = encodeur.encode(UUID.randomUUID().toString());
    }

    @PostMapping("/connexion")
    @Transactional
    public ReponseConnexion connexion(@Valid @RequestBody DemandeConnexion demande) {
        Utilisateur utilisateur = utilisateurs.findByEmail(Utilisateur.normaliserEmail(demande.email()))
                .orElse(null);
        String empreinte = utilisateur != null ? utilisateur.getMotDePasse() : empreinteFactice;
        boolean motDePasseCorrect = encodeur.matches(demande.motDePasse(), empreinte);
        if (utilisateur == null || !motDePasseCorrect || !utilisateur.isActif()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, IDENTIFIANTS_INCORRECTS);
        }
        utilisateur.noterConnexion();
        JetonService.Jeton jeton = jetons.delivrer(utilisateur);
        return new ReponseConnexion(jeton.valeur(), jeton.expiration(), UtilisateurConnecte.de(utilisateur));
    }

    /** Profil de l'utilisateur du jeton : sert au frontend à vérifier que le compte est toujours actif. */
    @GetMapping("/moi")
    @Transactional(readOnly = true)
    public UtilisateurConnecte moi(@AuthenticationPrincipal Jwt jwt) {
        return utilisateurs.findById(Long.valueOf(jwt.getSubject()))
                .filter(Utilisateur::isActif)
                .map(UtilisateurConnecte::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public record DemandeConnexion(@NotBlank @Email String email, @NotBlank String motDePasse) {
    }

    public record ReponseConnexion(String jeton, Instant expiration, UtilisateurConnecte utilisateur) {
    }

    public record UtilisateurConnecte(Long id, String nom, String prenom, String email, Role role) {
        static UtilisateurConnecte de(Utilisateur u) {
            return new UtilisateurConnecte(u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole());
        }
    }
}
