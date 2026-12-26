package td.insta.pfe.soutenance;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.soutenance.JuresDtos.DemandeJures;
import td.insta.pfe.soutenance.JuresDtos.JuresFiliere;

/**
 * Jurés autorisés d'une filière (US-75) : responsable de la filière et administrateur, sous la règle
 * {@code /api/plannings/**} de la configuration de sécurité.
 */
@RestController
@RequestMapping("/api/plannings/filieres/{filiereId}/jures")
public class JuresAutorisesController {

    private final JuresAutorisesService service;

    public JuresAutorisesController(JuresAutorisesService service) {
        this.service = service;
    }

    @GetMapping
    public JuresFiliere lire(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return service.lire(Long.valueOf(jwt.getSubject()), filiereId);
    }

    @PutMapping
    public JuresFiliere enregistrer(@PathVariable Long filiereId, @Valid @RequestBody DemandeJures demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.enregistrer(Long.valueOf(jwt.getSubject()), filiereId, demande);
    }
}
