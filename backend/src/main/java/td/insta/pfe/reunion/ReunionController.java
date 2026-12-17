package td.insta.pfe.reunion;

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

import td.insta.pfe.reunion.ReunionDtos.DemandeEtat;
import td.insta.pfe.reunion.ReunionDtos.DemandeReunion;
import td.insta.pfe.reunion.ReunionDtos.MesReunions;
import td.insta.pfe.reunion.ReunionDtos.ReunionVue;
import td.insta.pfe.reunion.ReunionDtos.TacheVue;

/**
 * Réunions d'encadrement (US-30) : consultées par le groupe et l'encadrant, consignées, corrigées
 * et supprimées par l'encadrant ; tâches marquées faites par les uns comme par l'autre.
 */
@RestController
@RequestMapping("/api/reunions")
public class ReunionController {

    private final ReunionService service;

    public ReunionController(ReunionService service) {
        this.service = service;
    }

    @GetMapping
    public MesReunions mesReunions(@AuthenticationPrincipal Jwt jwt) {
        return service.mesReunions(utilisateur(jwt));
    }

    @PostMapping("/projets/{projetId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ReunionVue consigner(@PathVariable Long projetId, @RequestBody DemandeReunion demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.consigner(utilisateur(jwt), projetId, demande);
    }

    @PutMapping("/{reunionId}")
    public ReunionVue corriger(@PathVariable Long reunionId, @RequestBody DemandeReunion demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.corriger(utilisateur(jwt), reunionId, demande);
    }

    @DeleteMapping("/{reunionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimer(@PathVariable Long reunionId, @AuthenticationPrincipal Jwt jwt) {
        service.supprimer(utilisateur(jwt), reunionId);
    }

    @PutMapping("/taches/{tacheId}")
    public TacheVue marquer(@PathVariable Long tacheId, @RequestBody DemandeEtat demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.marquer(utilisateur(jwt), tacheId, demande);
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
