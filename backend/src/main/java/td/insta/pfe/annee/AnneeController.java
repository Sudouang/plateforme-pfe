package td.insta.pfe.annee;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.annee.AnneeDtos.AnneeVue;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;

/** Années universitaires (US-13). Seule la lecture de l'année active est publique. */
@RestController
public class AnneeController {

    private final AnneeService service;

    public AnneeController(AnneeService service) {
        this.service = service;
    }

    /** Affichée sur la page de connexion et dans la barre d'outils ; 204 s'il n'y en a pas. */
    @GetMapping("/api/annees/active")
    public ResponseEntity<AnneeVue> active() {
        return service.active().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/admin/annees")
    public List<AnneeVue> lister() {
        return service.lister();
    }

    @PostMapping("/api/admin/annees")
    @ResponseStatus(HttpStatus.CREATED)
    public AnneeVue creer(@Valid @RequestBody DemandeAnnee demande) {
        return service.creer(demande);
    }

    @PutMapping("/api/admin/annees/{id}")
    public AnneeVue modifier(@PathVariable Long id, @Valid @RequestBody DemandeAnnee demande) {
        return service.modifier(id, demande);
    }

    @PostMapping("/api/admin/annees/{id}/activation")
    public AnneeVue activer(@PathVariable Long id) {
        return service.activer(id);
    }
}
