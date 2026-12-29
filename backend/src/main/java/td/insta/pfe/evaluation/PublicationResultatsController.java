package td.insta.pfe.evaluation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.evaluation.PublicationResultatsDtos.ApercuPublication;
import td.insta.pfe.evaluation.PublicationResultatsDtos.DemandePublication;
import td.insta.pfe.evaluation.PublicationResultatsDtos.PublicationFaite;

/** Publication des résultats d'une filière (US-52) : son responsable et l'administrateur. */
@RestController
@RequestMapping("/api/filieres/{filiereId}/publication-resultats")
public class PublicationResultatsController {

    private final PublicationResultatsService service;

    public PublicationResultatsController(PublicationResultatsService service) {
        this.service = service;
    }

    @GetMapping
    public ApercuPublication apercu(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return service.apercu(Long.valueOf(jwt.getSubject()), filiereId);
    }

    @PostMapping
    public PublicationFaite publier(@PathVariable Long filiereId, @RequestBody DemandePublication demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.publier(Long.valueOf(jwt.getSubject()), filiereId, demande);
    }
}
