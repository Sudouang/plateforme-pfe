package td.insta.pfe.avancement;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.avancement.AvancementDtos.Avancement;

@RestController
@RequestMapping("/api/avancement")
public class AvancementController {

    private final AvancementService service;

    public AvancementController(AvancementService service) {
        this.service = service;
    }

    @GetMapping
    public Avancement avancement(@AuthenticationPrincipal Jwt jwt) {
        return service.avancement(Long.valueOf(jwt.getSubject()));
    }
}
