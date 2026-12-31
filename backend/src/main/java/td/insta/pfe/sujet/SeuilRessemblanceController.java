package td.insta.pfe.sujet;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import td.insta.pfe.sujet.SeuilRessemblanceService.Reglage;

/** Réglage des sujets à comparer (US-57), réservé à l'administrateur. */
@RestController
@RequestMapping("/api/admin/seuil-ressemblance")
public class SeuilRessemblanceController {

    private final SeuilRessemblanceService service;

    public SeuilRessemblanceController(SeuilRessemblanceService service) {
        this.service = service;
    }

    public record DemandeSeuil(@NotNull Integer seuil) {
    }

    @GetMapping
    public Reglage lire() {
        return service.reglage();
    }

    @PutMapping
    public Reglage regler(@Valid @RequestBody DemandeSeuil demande, @AuthenticationPrincipal Jwt jwt) {
        return service.regler(demande.seuil(), Long.valueOf(jwt.getSubject()));
    }
}
