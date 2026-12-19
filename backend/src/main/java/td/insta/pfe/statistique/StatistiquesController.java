package td.insta.pfe.statistique;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.statistique.StatistiquesDtos.Statistiques;

@RestController
@RequestMapping("/api/statistiques")
public class StatistiquesController {

    private final StatistiquesService service;

    public StatistiquesController(StatistiquesService service) {
        this.service = service;
    }

    @GetMapping
    public Statistiques statistiques(@AuthenticationPrincipal Jwt jwt) {
        return service.statistiques(Long.valueOf(jwt.getSubject()));
    }
}
