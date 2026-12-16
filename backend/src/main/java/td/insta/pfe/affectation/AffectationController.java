package td.insta.pfe.affectation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.affectation.AffectationDtos.DemandeAjustement;
import td.insta.pfe.affectation.AffectationDtos.Filieres;
import td.insta.pfe.affectation.AffectationDtos.ResultatAffectation;

/** Affectation des sujets (US-23, US-24) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/affectations")
public class AffectationController {

    private final AffectationService service;
    private final PublicationService publication;

    public AffectationController(AffectationService service, PublicationService publication) {
        this.service = service;
        this.publication = publication;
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

    /** Ajuste le sujet d'un groupe ; après publication, l'ajustement s'applique aussitôt. */
    @PutMapping("/{filiereId}/groupes/{groupeId}")
    public ResultatAffectation ajuster(@PathVariable Long filiereId, @PathVariable Long groupeId,
            @RequestBody DemandeAjustement demande, @AuthenticationPrincipal Jwt jwt) {
        return publication.ajuster(Long.valueOf(jwt.getSubject()), filiereId, groupeId, demande);
    }

    /** Publie l'affectation : les projets sont créés, étudiants et encadrants prévenus. */
    @PostMapping("/{filiereId}/publication")
    public ResultatAffectation publier(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return publication.publier(Long.valueOf(jwt.getSubject()), filiereId);
    }
}
