package td.insta.pfe.voeu;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.voeu.VoeuxDtos.CalendrierFiliere;
import td.insta.pfe.voeu.VoeuxDtos.Calendriers;
import td.insta.pfe.voeu.VoeuxDtos.DemandeDateLimite;

/** Date limite des vœux par filière (US-22) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/calendrier-voeux")
public class CalendrierVoeuxController {

    private final CalendrierVoeuxService service;

    public CalendrierVoeuxController(CalendrierVoeuxService service) {
        this.service = service;
    }

    @GetMapping
    public Calendriers calendriers(@AuthenticationPrincipal Jwt jwt) {
        return service.calendriers(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/{filiereId}")
    public CalendrierFiliere fixer(@PathVariable Long filiereId, @Valid @RequestBody DemandeDateLimite demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.fixer(Long.valueOf(jwt.getSubject()), filiereId, demande.dateLimite());
    }
}
