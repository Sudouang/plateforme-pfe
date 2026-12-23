package td.insta.pfe.soutenance;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlanning;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.PlanningDtos.Plannings;

/** Planning des soutenances par filière (US-41) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/plannings")
public class PlanningController {

    private final PlanningService service;

    public PlanningController(PlanningService service) {
        this.service = service;
    }

    @GetMapping
    public Plannings plannings(@AuthenticationPrincipal Jwt jwt) {
        return service.plannings(Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/generer")
    public PlanningFiliere generer(@Valid @RequestBody DemandePlanning demande, @AuthenticationPrincipal Jwt jwt) {
        return service.generer(Long.valueOf(jwt.getSubject()), demande);
    }
}
