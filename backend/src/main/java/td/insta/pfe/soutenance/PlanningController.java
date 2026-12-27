package td.insta.pfe.soutenance;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.soutenance.PlanningDtos.ChoixJury;
import td.insta.pfe.soutenance.PlanningDtos.ControlesPublication;
import td.insta.pfe.soutenance.PlanningDtos.DemandeDeplacement;
import td.insta.pfe.soutenance.PlanningDtos.DemandeMembre;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlacement;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlanning;
import td.insta.pfe.soutenance.PlanningDtos.DemandePublication;
import td.insta.pfe.soutenance.PlanningDtos.Places;
import td.insta.pfe.soutenance.PlanningDtos.PlacesProjet;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.PlanningDtos.Plannings;
import td.insta.pfe.soutenance.PlanningDtos.PropositionJury;

/** Planning des soutenances par filière (US-41) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/plannings")
public class PlanningController {

    private final PlanningService service;
    private final DeplacementService deplacements;
    private final RemplacementJureService remplacements;
    private final PlacementService placements;
    private final PublicationPlanningService publication;

    public PlanningController(PlanningService service, DeplacementService deplacements,
            RemplacementJureService remplacements, PlacementService placements,
            PublicationPlanningService publication) {
        this.service = service;
        this.deplacements = deplacements;
        this.remplacements = remplacements;
        this.placements = placements;
        this.publication = publication;
    }

    @GetMapping
    public Plannings plannings(@AuthenticationPrincipal Jwt jwt) {
        return service.plannings(Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/generer")
    public PlanningFiliere generer(@Valid @RequestBody DemandePlanning demande, @AuthenticationPrincipal Jwt jwt) {
        return service.generer(Long.valueOf(jwt.getSubject()), demande);
    }

    /** US-44 : état de chaque case de la grille pour déplacer cette soutenance. */
    @GetMapping("/{planningId}/soutenances/{soutenanceId}/places")
    public Places places(@PathVariable Long planningId, @PathVariable Long soutenanceId,
            @AuthenticationPrincipal Jwt jwt) {
        return deplacements.places(Long.valueOf(jwt.getSubject()), planningId, soutenanceId);
    }

    /** US-44 : déplace la soutenance, jury conservé ; refusé si une contrainte dure est violée. */
    @PutMapping("/{planningId}/soutenances/{soutenanceId}/place")
    public PlanningFiliere deplacer(@PathVariable Long planningId, @PathVariable Long soutenanceId,
            @Valid @RequestBody DemandeDeplacement demande, @AuthenticationPrincipal Jwt jwt) {
        return deplacements.deplacer(Long.valueOf(jwt.getSubject()), planningId, soutenanceId, demande);
    }

    /**
     * US-76 : personnes proposées pour un rôle du jury (PRESIDENT, RAPPORTEUR ou EXAMINATEUR), avec la
     * raison des refus. L'encadrant est refusé (400).
     */
    @GetMapping("/{planningId}/soutenances/{soutenanceId}/jury/{role}/choix")
    public ChoixJury choixJury(@PathVariable Long planningId, @PathVariable Long soutenanceId,
            @PathVariable String role, @AuthenticationPrincipal Jwt jwt) {
        return remplacements.choix(Long.valueOf(jwt.getSubject()), planningId, soutenanceId,
                RemplacementJureService.role(role));
    }

    /** US-76 : remplace le membre qui tient ce rôle, ou échange deux rôles si la personne siège déjà. */
    @PutMapping("/{planningId}/soutenances/{soutenanceId}/jury/{role}")
    public PlanningFiliere changerMembre(@PathVariable Long planningId, @PathVariable Long soutenanceId,
            @PathVariable String role, @Valid @RequestBody DemandeMembre demande, @AuthenticationPrincipal Jwt jwt) {
        return remplacements.changer(Long.valueOf(jwt.getSubject()), planningId, soutenanceId,
                RemplacementJureService.role(role), demande);
    }

    /** US-77 : chaque place de la période pour cette soutenance non placée, possible ou avec sa raison. */
    @GetMapping("/{planningId}/non-placees/{projetId}/places")
    public PlacesProjet placesNonPlacee(@PathVariable Long planningId, @PathVariable Long projetId,
            @AuthenticationPrincipal Jwt jwt) {
        return placements.places(Long.valueOf(jwt.getSubject()), planningId, projetId);
    }

    /** US-77 : le jury proposé pour cette place, selon la règle du glouton, et les jurés possibles. */
    @GetMapping("/{planningId}/non-placees/{projetId}/jury")
    public PropositionJury propositionJury(@PathVariable Long planningId, @PathVariable Long projetId,
            @RequestParam Long creneauId, @RequestParam Long salleId, @AuthenticationPrincipal Jwt jwt) {
        return placements.proposition(Long.valueOf(jwt.getSubject()), planningId, projetId, creneauId, salleId);
    }

    /** US-77 : place la soutenance avec le jury choisi ; refusé si une contrainte dure est violée. */
    @PostMapping("/{planningId}/non-placees/{projetId}/placement")
    public PlanningFiliere placer(@PathVariable Long planningId, @PathVariable Long projetId,
            @Valid @RequestBody DemandePlacement demande, @AuthenticationPrincipal Jwt jwt) {
        return placements.placer(Long.valueOf(jwt.getSubject()), planningId, projetId, demande);
    }

    /** US-45 : ce qui empêcherait de publier maintenant, les avertissements et les soutenances non placées. */
    @GetMapping("/{planningId}/publication")
    public ControlesPublication controlesPublication(@PathVariable Long planningId, @AuthenticationPrincipal Jwt jwt) {
        return publication.controles(Long.valueOf(jwt.getSubject()), planningId);
    }

    /** US-45 : publie le planning ; refusé si une contrainte dure est violée ou si les non placées ne sont pas confirmées. */
    @PostMapping("/{planningId}/publication")
    public PlanningFiliere publier(@PathVariable Long planningId, @Valid @RequestBody DemandePublication demande,
            @AuthenticationPrincipal Jwt jwt) {
        return publication.publier(Long.valueOf(jwt.getSubject()), planningId, demande);
    }
}
