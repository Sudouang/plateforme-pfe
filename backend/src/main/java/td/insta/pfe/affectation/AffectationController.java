package td.insta.pfe.affectation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.affectation.AffectationDtos.Filieres;
import td.insta.pfe.affectation.AffectationDtos.ResultatAffectation;

/** Affectation automatique des sujets (US-23) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/affectations")
public class AffectationController {

    private final AffectationService service;

    public AffectationController(AffectationService service) {
        this.service = service;
    }

    @GetMapping
    public Filieres filieres(@AuthenticationPrincipal Jwt jwt) {
        return service.filieres(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{filiereId}")
    public ResultatAffectation resultat(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return service.resultat(Long.valueOf(jwt.getSubject()), filiereId);
    }

    /** Lance l'affectation, ou la relance : le résultat précédent est remplacé. */
    @PostMapping("/{filiereId}/lancement")
    public ResultatAffectation lancer(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return service.lancer(Long.valueOf(jwt.getSubject()), filiereId);
    }
}
