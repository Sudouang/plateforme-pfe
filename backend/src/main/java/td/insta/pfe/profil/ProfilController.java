package td.insta.pfe.profil;

import java.util.List;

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
 * aussi par e-mail les avis secondaires. Les avis importants partent toujours. Un enseignant ou
 * un responsable de filière y saisit aussi ses spécialités (US-74).
 */
@RestController
@RequestMapping("/api/profil")
public class ProfilController {

    private final UtilisateurRepository utilisateurs;
    private final SpecialitesService specialites;

    public ProfilController(UtilisateurRepository utilisateurs, SpecialitesService specialites) {
        this.utilisateurs = utilisateurs;
        this.specialites = specialites;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Profil profil(@AuthenticationPrincipal Jwt jwt) {
        return profil(utilisateur(jwt));
    }

    @PutMapping("/preferences")
    @Transactional
    public Profil preferences(@Valid @RequestBody Preferences preferences, @AuthenticationPrincipal Jwt jwt) {
        Utilisateur u = utilisateur(jwt);
        u.choisirCourrielsSecondaires(preferences.courrielsSecondaires());
        return profil(u);
    }

    /** US-74 : remplace toutes les spécialités de l'enseignant ou du responsable connecté. */
    @PutMapping("/specialites")
    @Transactional
    public Profil modifierSpecialites(@Valid @RequestBody Specialites demande, @AuthenticationPrincipal Jwt jwt) {
        Utilisateur u = utilisateur(jwt);
        return Profil.de(u, specialites.remplacer(u, demande.specialites()));
    }

    /** US-74 : domaines des sujets, proposés pendant la saisie des spécialités. */
    @GetMapping("/specialites/suggestions")
    public List<String> suggestions() {
        return specialites.suggestions();
    }

    private Profil profil(Utilisateur u) {
        return Profil.de(u, SpecialitesService.concerne(u) ? specialites.de(u) : null);
    }

    private Utilisateur utilisateur(Jwt jwt) {
        return utilisateurs.findById(Long.valueOf(jwt.getSubject())).filter(Utilisateur::isActif)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** {@code specialites} vaut {@code null} pour un rôle qui n'en a pas (étudiant, administrateur, externe). */
    public record Profil(Long id, String nom, String prenom, String email, Role role, boolean courrielsSecondaires,
            List<String> specialites) {
        static Profil de(Utilisateur u, List<String> specialites) {
            return new Profil(u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(),
                    u.isCourrielsSecondaires(), specialites);
        }
    }

    public record Preferences(@NotNull Boolean courrielsSecondaires) {
    }

    public record Specialites(@NotNull List<String> specialites) {
    }
}
