package td.insta.pfe.soutenance;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.soutenance.DisponibiliteDtos.DemandeDisponibilites;
import td.insta.pfe.soutenance.DisponibiliteDtos.MesDisponibilites;

/**
 * Mes disponibilités pour les soutenances (US-40) : enseignants, responsables de filière et
 * encadrants externes. Chacun ne voit et ne modifie que les siennes : aucun identifiant dans l'adresse.
 */
@RestController
@RequestMapping("/api/soutenances/disponibilites")
public class DisponibiliteController {

    private final DisponibiliteService service;

    public DisponibiliteController(DisponibiliteService service) {
        this.service = service;
    }

    @GetMapping
    public MesDisponibilites mes(@AuthenticationPrincipal Jwt jwt) {
        return service.mes(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping
    public MesDisponibilites enregistrer(@Valid @RequestBody DemandeDisponibilites demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.enregistrer(Long.valueOf(jwt.getSubject()), demande);
    }
}
