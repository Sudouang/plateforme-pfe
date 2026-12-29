package td.insta.pfe.evaluation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.evaluation.ResultatsDtos.DemandeAnnulation;
import td.insta.pfe.evaluation.ResultatsDtos.DemandeValidation;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;

/** Validation des notes d'une soutenance (US-52) : responsable de la filière et administrateur. */
@RestController
@RequestMapping("/api/soutenances/{soutenanceId}/validation")
public class ValidationNotesController {

    private final ValidationNotesService service;

    public ValidationNotesController(ValidationNotesService service) {
        this.service = service;
    }

    @PostMapping
    public ResultatSoutenance valider(@PathVariable Long soutenanceId, @RequestBody DemandeValidation demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.valider(Long.valueOf(jwt.getSubject()), soutenanceId, demande);
    }

    @PostMapping("/annulation")
    public ResultatSoutenance annuler(@PathVariable Long soutenanceId, @RequestBody DemandeAnnulation demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.annuler(Long.valueOf(jwt.getSubject()), soutenanceId, demande);
    }
}
