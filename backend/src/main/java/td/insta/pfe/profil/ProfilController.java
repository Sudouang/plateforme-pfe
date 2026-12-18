package td.insta.pfe.profil;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * « Mon profil » (US-33) : l'utilisateur connecté, quel que soit son rôle, choisit s'il reçoit
 * aussi par e-mail les avis secondaires. Les avis importants partent toujours.
 */
@RestController
@RequestMapping("/api/profil")
public class ProfilController {

    private final UtilisateurRepository utilisateurs;

    public ProfilController(UtilisateurRepository utilisateurs) {
        this.utilisateurs = utilisateurs;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Profil profil(@AuthenticationPrincipal Jwt jwt) {
        return Profil.de(utilisateur(jwt));
    }

    @PutMapping("/preferences")
    @Transactional
    public Profil preferences(@Valid @RequestBody Preferences preferences, @AuthenticationPrincipal Jwt jwt) {
        Utilisateur u = utilisateur(jwt);
        u.choisirCourrielsSecondaires(preferences.courrielsSecondaires());
        return Profil.de(u);
    }

    private Utilisateur utilisateur(Jwt jwt) {
        return utilisateurs.findById(Long.valueOf(jwt.getSubject())).filter(Utilisateur::isActif)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public record Profil(Long id, String nom, String prenom, String email, Role role, boolean courrielsSecondaires) {
        static Profil de(Utilisateur u) {
            return new Profil(u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(),
                    u.isCourrielsSecondaires());
        }
    }

    public record Preferences(@NotNull Boolean courrielsSecondaires) {
    }
}
