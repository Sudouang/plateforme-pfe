package td.insta.pfe.binome;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.binome.BinomeDtos.DemandeInvitation;
import td.insta.pfe.binome.BinomeDtos.Etudiant;
import td.insta.pfe.binome.BinomeDtos.MonBinome;

/** Binôme de l'étudiant connecté (US-20). Réservé aux étudiants dans SecurityConfig. */
@RestController
@RequestMapping("/api/binome")
public class BinomeController {

    private final BinomeService service;

    public BinomeController(BinomeService service) {
        this.service = service;
    }

    @GetMapping
    public MonBinome etat(@AuthenticationPrincipal Jwt jwt) {
        return service.etat(utilisateur(jwt));
    }

    @GetMapping("/camarades")
    public List<Etudiant> camarades(@RequestParam(required = false) String texte, @AuthenticationPrincipal Jwt jwt) {
        return service.camarades(utilisateur(jwt), texte);
    }

    @PostMapping("/invitation")
    public MonBinome inviter(@Valid @RequestBody DemandeInvitation demande, @AuthenticationPrincipal Jwt jwt) {
        return service.inviter(utilisateur(jwt), demande.etudiantId());
    }

    @DeleteMapping("/invitation")
    public MonBinome annuler(@AuthenticationPrincipal Jwt jwt) {
        return service.annuler(utilisateur(jwt));
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
