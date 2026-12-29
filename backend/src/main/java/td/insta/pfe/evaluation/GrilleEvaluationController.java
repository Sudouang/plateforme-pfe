package td.insta.pfe.evaluation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeGrille;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.GrilleFiliere;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.Grilles;

/** Grille d'évaluation par filière (US-49) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/filieres")
public class GrilleEvaluationController {

    private final GrilleEvaluationService service;

    public GrilleEvaluationController(GrilleEvaluationService service) {
        this.service = service;
    }

    /** Les grilles de toutes les filières de l'utilisateur, pour l'écran « Grille d'évaluation ». */
    @GetMapping("/grilles-evaluation")
    public Grilles grilles(@AuthenticationPrincipal Jwt jwt) {
        return service.grilles(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{filiereId}/grille-evaluation")
    public GrilleFiliere lire(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return service.lire(Long.valueOf(jwt.getSubject()), filiereId);
    }

    @PutMapping("/{filiereId}/grille-evaluation")
    public GrilleFiliere enregistrer(@PathVariable Long filiereId, @Valid @RequestBody DemandeGrille demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.enregistrer(Long.valueOf(jwt.getSubject()), filiereId, demande);
    }
}
