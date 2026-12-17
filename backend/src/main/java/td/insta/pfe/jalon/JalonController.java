package td.insta.pfe.jalon;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.jalon.JalonDtos.DemandeJalons;
import td.insta.pfe.jalon.JalonDtos.Jalons;
import td.insta.pfe.jalon.JalonDtos.JalonsFiliere;
import td.insta.pfe.jalon.JalonDtos.MesJalons;

/**
 * Jalons de l'année (US-26) : le responsable de filière (ou l'administrateur) les définit ;
 * étudiants et encadrants consultent ceux qui les concernent.
 */
@RestController
@RequestMapping("/api/jalons")
public class JalonController {

    private final JalonService service;

    public JalonController(JalonService service) {
        this.service = service;
    }

    @GetMapping
    public Jalons jalons(@AuthenticationPrincipal Jwt jwt) {
        return service.jalons(utilisateur(jwt));
    }

    @PutMapping("/{filiereId}")
    public JalonsFiliere definir(@PathVariable Long filiereId, @Valid @RequestBody DemandeJalons demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.definir(utilisateur(jwt), filiereId, demande.jalons());
    }

    @GetMapping("/mes-jalons")
    public MesJalons mesJalons(@AuthenticationPrincipal Jwt jwt) {
        return service.mesJalons(utilisateur(jwt));
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
