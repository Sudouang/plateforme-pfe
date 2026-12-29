package td.insta.pfe.soutenance;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.soutenance.MesSoutenancesDtos.AnneePrecedente;
import td.insta.pfe.soutenance.MesSoutenancesDtos.MaSoutenance;

/** US-48 : chacun consulte ses propres soutenances, d'après son jeton. */
@RestController
@RequestMapping("/api/soutenances/mes-soutenances")
public class MesSoutenancesController {

    private final MesSoutenancesService service;

    public MesSoutenancesController(MesSoutenancesService service) {
        this.service = service;
    }

    @GetMapping
    public List<MaSoutenance> mes(@AuthenticationPrincipal Jwt jwt) {
        return service.mes(Long.valueOf(jwt.getSubject()));
    }

    /** US-54 : réservé à l'étudiant ; vide s'il n'a rien eu avant l'année active. */
    @GetMapping("/annees-precedentes")
    public List<AnneePrecedente> anneesPrecedentes(@AuthenticationPrincipal Jwt jwt) {
        return service.anneesPrecedentes(Long.valueOf(jwt.getSubject()));
    }
}
