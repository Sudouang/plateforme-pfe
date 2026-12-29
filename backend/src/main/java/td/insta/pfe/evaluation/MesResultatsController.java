package td.insta.pfe.evaluation;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.evaluation.MesResultatsDtos.MonResultat;

/** US-53 : l'étudiant lit ses résultats publiés, d'après son jeton : aucune adresse ne désigne ceux d'un autre. */
@RestController
@RequestMapping("/api/soutenances/mes-resultats")
public class MesResultatsController {

    private final MesResultatsService service;

    public MesResultatsController(MesResultatsService service) {
        this.service = service;
    }

    @GetMapping
    public List<MonResultat> mes(@AuthenticationPrincipal Jwt jwt) {
        return service.mes(Long.valueOf(jwt.getSubject()));
    }
}
