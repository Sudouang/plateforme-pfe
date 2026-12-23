package td.insta.pfe.soutenance;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.soutenance.SalleDtos.DemandeActivation;
import td.insta.pfe.soutenance.SalleDtos.DemandeSalle;
import td.insta.pfe.soutenance.SalleDtos.SalleVue;

/**
 * Administration des salles de soutenance (US-38). Sous {@code /api/admin/**} : réservé au rôle
 * ADMINISTRATEUR par {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/api/admin/salles")
public class SalleController {

    private final SalleService service;

    public SalleController(SalleService service) {
        this.service = service;
    }

    @GetMapping
    public List<SalleVue> lister() {
        return service.lister();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SalleVue creer(@Valid @RequestBody DemandeSalle demande) {
        return service.creer(demande);
    }

    @PutMapping("/{id}")
    public SalleVue modifier(@PathVariable Long id, @Valid @RequestBody DemandeSalle demande) {
        return service.modifier(id, demande);
    }

    @PatchMapping("/{id}/activation")
    public SalleVue activation(@PathVariable Long id, @RequestBody DemandeActivation demande) {
        return service.changerActivation(id, demande.actif());
    }
}
