package td.insta.pfe.binome;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.binome.BinomeDtos.DemandeRegle;
import td.insta.pfe.binome.BinomeDtos.RegleFiliere;
import td.insta.pfe.binome.BinomeDtos.Regles;

/** Binômes permis ou non par filière (US-20) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/regles-binome")
public class RegleBinomeController {

    private final RegleBinomeService service;

    public RegleBinomeController(RegleBinomeService service) {
        this.service = service;
    }

    @GetMapping
    public Regles regles(@AuthenticationPrincipal Jwt jwt) {
        return service.regles(utilisateur(jwt));
    }

    @PutMapping("/{filiereId}")
    public RegleFiliere definir(@PathVariable Long filiereId, @Valid @RequestBody DemandeRegle demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.definir(utilisateur(jwt), filiereId, demande.binomesAutorises());
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
