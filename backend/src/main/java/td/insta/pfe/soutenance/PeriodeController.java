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
import td.insta.pfe.soutenance.PeriodeDtos.DemandePeriode;
import td.insta.pfe.soutenance.PeriodeDtos.PeriodeFiliere;
import td.insta.pfe.soutenance.PeriodeDtos.Periodes;

/** Période et créneaux des soutenances par filière (US-39) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/soutenances/periodes")
public class PeriodeController {

    private final PeriodeService service;

    public PeriodeController(PeriodeService service) {
        this.service = service;
    }

    @GetMapping
    public Periodes periodes(@AuthenticationPrincipal Jwt jwt) {
        return service.periodes(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/{filiereId}")
    public PeriodeFiliere definir(@PathVariable Long filiereId, @Valid @RequestBody DemandePeriode demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.definir(Long.valueOf(jwt.getSubject()), filiereId, demande);
    }
}
