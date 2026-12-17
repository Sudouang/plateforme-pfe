package td.insta.pfe.livrable;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.livrable.LivrableDtos.DemandeRelecture;
import td.insta.pfe.livrable.LivrableDtos.LivrableVue;
import td.insta.pfe.livrable.LivrableService.Telechargement;

/**
 * Livrables (US-27) : dépôt par un membre du groupe, téléchargement par ceux qui suivent le projet,
 * relecture par l'encadrant (US-29).
 */
@RestController
@RequestMapping("/api/livrables")
public class LivrableController {

    private final LivrableService service;

    public LivrableController(LivrableService service) {
        this.service = service;
    }

    /**
     * Le fichier arrive brut, son nom (encodé comme une composante d'URL) dans l'en-tête X-Nom-Fichier :
     * le service le lit par flux et s'arrête à 20 Mo, sans relever la limite des formulaires multipart.
     */
    @PostMapping(path = "/jalons/{jalonId}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public LivrableVue deposer(@PathVariable Long jalonId,
            @RequestHeader(name = "X-Nom-Fichier", required = false) String nom, InputStream flux,
            @AuthenticationPrincipal Jwt jwt) {
        return service.deposer(Long.valueOf(jwt.getSubject()), jalonId, nom, flux);
    }

    /** US-29 : l'encadrant marque la dernière version « à revoir » ou « validée ». */
    @PutMapping("/{livrableId}/relecture")
    public LivrableVue relire(@PathVariable Long livrableId, @RequestBody DemandeRelecture demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.relire(Long.valueOf(jwt.getSubject()), livrableId, demande);
    }

    @GetMapping("/{livrableId}/fichier")
    public ResponseEntity<byte[]> telecharger(@PathVariable Long livrableId, @AuthenticationPrincipal Jwt jwt) {
        Telechargement t = service.telecharger(Long.valueOf(jwt.getSubject()), livrableId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(t.format().getTypeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(t.fichier().nom(), StandardCharsets.UTF_8).build().toString())
                .body(t.fichier().contenu());
    }
}
