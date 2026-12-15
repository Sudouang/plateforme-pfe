package td.insta.pfe.sujet;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.sujet.SujetDtos.DemandeRefus;
import td.insta.pfe.sujet.SujetDtos.DemandeSujet;
import td.insta.pfe.sujet.SujetDtos.SujetAValider;
import td.insta.pfe.sujet.SujetDtos.SujetResume;
import td.insta.pfe.sujet.SujetDtos.SujetVue;

/** Sujets de PFE (US-14 à US-16). Les droits par rôle sont fixés dans SecurityConfig. */
@RestController
@RequestMapping("/api/sujets")
public class SujetController {

    private final SujetService service;

    public SujetController(SujetService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SujetVue proposer(@Valid @RequestBody DemandeSujet demande, @AuthenticationPrincipal Jwt jwt) {
        return service.proposer(demande, utilisateur(jwt));
    }

    @GetMapping("/mes-sujets")
    public List<SujetResume> mesSujets(@AuthenticationPrincipal Jwt jwt) {
        return service.mesSujets(utilisateur(jwt));
    }

    @GetMapping("/a-valider")
    public List<SujetAValider> aValider(@AuthenticationPrincipal Jwt jwt) {
        return service.aValider(utilisateur(jwt));
    }

    @GetMapping("/domaines")
    public List<String> domaines() {
        return service.domaines();
    }

    @GetMapping("/{id}")
    public SujetVue consulter(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.consulter(id, utilisateur(jwt));
    }

    @PutMapping("/{id}")
    public SujetVue modifier(@PathVariable Long id, @Valid @RequestBody DemandeSujet demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.modifier(id, demande, utilisateur(jwt));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirer(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        service.retirer(id, utilisateur(jwt));
    }

    @PostMapping("/{id}/soumission")
    public SujetVue soumettre(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.soumettre(id, utilisateur(jwt));
    }

    @PostMapping("/{id}/validation")
    public SujetVue valider(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.valider(id, utilisateur(jwt));
    }

    @PostMapping("/{id}/refus")
    public SujetVue refuser(@PathVariable Long id, @Valid @RequestBody DemandeRefus demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.refuser(id, demande.motif(), utilisateur(jwt));
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
