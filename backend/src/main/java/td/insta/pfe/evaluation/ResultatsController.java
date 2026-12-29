package td.insta.pfe.evaluation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.evaluation.ResultatsDtos.Resultats;

/** Résultats des soutenances par filière (US-51) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/filieres/resultats")
public class ResultatsController {

    private final ResultatsService service;

    public ResultatsController(ResultatsService service) {
        this.service = service;
    }

    /** @param anneeId une année passée, en lecture seule (US-54) ; l'année active si absent */
    @GetMapping
    public Resultats resultats(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) Long anneeId) {
        return service.resultats(Long.valueOf(jwt.getSubject()), anneeId);
    }
}
