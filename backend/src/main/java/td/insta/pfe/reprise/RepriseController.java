package td.insta.pfe.reprise;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.reprise.RepriseDtos.DemandeReprise;
import td.insta.pfe.reprise.RepriseDtos.Preparation;
import td.insta.pfe.reprise.RepriseDtos.Reprises;

/** Projets non soutenus repris dans l'année active (US-80) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/reprises")
public class RepriseController {

    private final RepriseService service;

    public RepriseController(RepriseService service) {
        this.service = service;
    }

    @GetMapping
    public Reprises liste(@AuthenticationPrincipal Jwt jwt) {
        return service.liste(Long.valueOf(jwt.getSubject()));
    }

    /** Un projet d'une année passée, avec ce qui empêche sa reprise ou doit être confirmé. */
    @GetMapping("/{projetId}")
    public Preparation preparer(@PathVariable Long projetId, @AuthenticationPrincipal Jwt jwt) {
        return service.preparer(Long.valueOf(jwt.getSubject()), projetId);
    }

    /** {@code projetId} : le projet d'une année passée. */
    @PostMapping("/{projetId}")
    public Reprises reprendre(@PathVariable Long projetId, @Valid @RequestBody DemandeReprise demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.reprendre(Long.valueOf(jwt.getSubject()), projetId, demande);
    }

    /** {@code projetId} : le projet repris, de l'année active. */
    @DeleteMapping("/{projetId}")
    public Reprises annuler(@PathVariable Long projetId, @AuthenticationPrincipal Jwt jwt) {
        return service.annuler(Long.valueOf(jwt.getSubject()), projetId);
    }
}
