package td.insta.pfe.soutenance;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.soutenance.PlanningDtos.DemandeDeplacement;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlanning;
import td.insta.pfe.soutenance.PlanningDtos.Places;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.PlanningDtos.Plannings;

/** Planning des soutenances par filière (US-41) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/plannings")
public class PlanningController {

    private final PlanningService service;
    private final DeplacementService deplacements;

    public PlanningController(PlanningService service, DeplacementService deplacements) {
        this.service = service;
        this.deplacements = deplacements;
    }

    @GetMapping
    public Plannings plannings(@AuthenticationPrincipal Jwt jwt) {
        return service.plannings(Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/generer")
    public PlanningFiliere generer(@Valid @RequestBody DemandePlanning demande, @AuthenticationPrincipal Jwt jwt) {
        return service.generer(Long.valueOf(jwt.getSubject()), demande);
    }

    /** US-44 : état de chaque case de la grille pour déplacer cette soutenance. */
    @GetMapping("/{planningId}/soutenances/{soutenanceId}/places")
    public Places places(@PathVariable Long planningId, @PathVariable Long soutenanceId,
            @AuthenticationPrincipal Jwt jwt) {
        return deplacements.places(Long.valueOf(jwt.getSubject()), planningId, soutenanceId);
    }

    /** US-44 : déplace la soutenance, jury conservé ; refusé si une contrainte dure est violée. */
    @PutMapping("/{planningId}/soutenances/{soutenanceId}/place")
    public PlanningFiliere deplacer(@PathVariable Long planningId, @PathVariable Long soutenanceId,
            @Valid @RequestBody DemandeDeplacement demande, @AuthenticationPrincipal Jwt jwt) {
        return deplacements.deplacer(Long.valueOf(jwt.getSubject()), planningId, soutenanceId, demande);
    }
}
