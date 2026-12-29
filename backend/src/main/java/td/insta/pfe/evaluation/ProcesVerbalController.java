package td.insta.pfe.evaluation;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Procès-verbal d'une soutenance en PDF (US-51) : responsable de la filière et administrateur. */
@RestController
@RequestMapping("/api/soutenances/{soutenanceId}/proces-verbal")
public class ProcesVerbalController {

    private final ProcesVerbalService service;

    public ProcesVerbalController(ProcesVerbalService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<byte[]> pdf(@PathVariable Long soutenanceId, @AuthenticationPrincipal Jwt jwt) {
        return service.pdf(Long.valueOf(jwt.getSubject()), soutenanceId).telechargement(MediaType.APPLICATION_PDF);
    }
}
