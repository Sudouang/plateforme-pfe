package td.insta.pfe.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Routes publiques du mot de passe oublié et de l'activation des comptes (US-09). */
@RestController
@RequestMapping("/api/auth")
public class MotDePasseController {

    private final MotDePasseService service;

    public MotDePasseController(MotDePasseService service) {
        this.service = service;
    }

    /** Toujours 202, que l'adresse existe ou non. */
    @PostMapping("/mot-de-passe-oublie")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void motDePasseOublie(@Valid @RequestBody DemandeReinitialisation demande) {
        service.demanderReinitialisation(demande.email());
    }

    @PostMapping("/mot-de-passe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void definir(@Valid @RequestBody NouveauMotDePasse demande) {
        service.definir(demande.jeton(), demande.motDePasse());
    }

    public record DemandeReinitialisation(@NotBlank @Email String email) {
    }

    public record NouveauMotDePasse(@NotBlank @Size(max = 100) String jeton,
            @NotBlank @Size(max = 72) String motDePasse) {
    }
}
