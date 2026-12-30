package td.insta.pfe.reprise;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.reprise.RepriseDtos.Candidats;
import td.insta.pfe.reprise.RepriseDtos.DemandeAnterieur;
import td.insta.pfe.reprise.RepriseDtos.DemandeReprise;
import td.insta.pfe.reprise.RepriseDtos.Preparation;
import td.insta.pfe.reprise.RepriseDtos.Reprises;

/** Projets non soutenus repris dans l'année active (US-80) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/reprises")
public class RepriseController {

    private final RepriseService service;
    private final ProjetAnterieurService anterieurs;
    private final ReinscriptionService reinscriptions;

    public RepriseController(RepriseService service, ProjetAnterieurService anterieurs,
            ReinscriptionService reinscriptions) {
        this.service = service;
        this.anterieurs = anterieurs;
        this.reinscriptions = reinscriptions;
    }

    /** Qui peut continuer un projet commencé avant la plateforme dans cette filière. */
    @GetMapping("/anterieurs/{filiereId}")
    public Candidats candidats(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return anterieurs.candidats(Long.valueOf(jwt.getSubject()), filiereId);
    }

    @PostMapping("/anterieurs/{filiereId}")
    public Reprises ajouter(@PathVariable Long filiereId, @Valid @RequestBody DemandeAnterieur demande,
            @AuthenticationPrincipal Jwt jwt) {
        anterieurs.ajouter(Long.valueOf(jwt.getSubject()), filiereId, demande);
        return liste(jwt);
    }

    /** Remet dans les listes de l'année un étudiant qui a déjà soutenu. */
    @PostMapping("/reinscriptions/{etudiantId}")
    public Reprises reinscrire(@PathVariable Long etudiantId, @AuthenticationPrincipal Jwt jwt) {
        reinscriptions.reinscrire(Long.valueOf(jwt.getSubject()), etudiantId);
        return liste(jwt);
    }

    @DeleteMapping("/reinscriptions/{etudiantId}")
    public Reprises annulerReinscription(@PathVariable Long etudiantId, @AuthenticationPrincipal Jwt jwt) {
        reinscriptions.annuler(Long.valueOf(jwt.getSubject()), etudiantId);
        return liste(jwt);
    }

    @GetMapping
    public Reprises liste(@AuthenticationPrincipal Jwt jwt) {
        return service.liste(Long.valueOf(jwt.getSubject()));
    }

    /** Un projet d'une année passée, avec ce qui empêche sa reprise ou doit être confirmé. */
    @GetMapping("/{projetId}")
    public Preparation preparer(@PathVariable Long projetId, @AuthenticationPrincipal Jwt jwt) {
        return service.preparer(Long.valueOf(jwt.getSubject()), projetId);
    }

    /** {@code projetId} : le projet d'une année passée. */
    @PostMapping("/{projetId}")
    public Reprises reprendre(@PathVariable Long projetId, @Valid @RequestBody DemandeReprise demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.reprendre(Long.valueOf(jwt.getSubject()), projetId, demande);
    }

    /** {@code projetId} : le projet repris, de l'année active. */
    @DeleteMapping("/{projetId}")
    public Reprises annuler(@PathVariable Long projetId, @AuthenticationPrincipal Jwt jwt) {
        return service.annuler(Long.valueOf(jwt.getSubject()), projetId);
    }
}
