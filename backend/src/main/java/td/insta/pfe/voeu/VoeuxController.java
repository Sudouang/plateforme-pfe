package td.insta.pfe.voeu;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.voeu.VoeuxDtos.DemandeVoeux;
import td.insta.pfe.voeu.VoeuxDtos.MesVoeux;

/** Vœux du groupe de l'étudiant connecté (US-22). Réservé aux étudiants dans SecurityConfig. */
@RestController
@RequestMapping("/api/voeux")
public class VoeuxController {

    private final VoeuxService service;

    public VoeuxController(VoeuxService service) {
        this.service = service;
    }

    @GetMapping
    public MesVoeux etat(@AuthenticationPrincipal Jwt jwt) {
        return service.etat(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping
    public MesVoeux enregistrer(@Valid @RequestBody DemandeVoeux demande, @AuthenticationPrincipal Jwt jwt) {
        return service.enregistrer(Long.valueOf(jwt.getSubject()), demande);
    }
}
