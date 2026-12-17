package td.insta.pfe.livrable;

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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import td.insta.pfe.livrable.LivrableDtos.LivrableVue;
import td.insta.pfe.livrable.LivrableService.Telechargement;

/** Livrables (US-27) : dépôt par un membre du groupe, téléchargement par ceux qui suivent le projet. */
@RestController
@RequestMapping("/api/livrables")
public class LivrableController {

    private final LivrableService service;

    public LivrableController(LivrableService service) {
        this.service = service;
    }

    @PostMapping(path = "/jalons/{jalonId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LivrableVue deposer(@PathVariable Long jalonId, @RequestParam("fichier") MultipartFile fichier,
            @AuthenticationPrincipal Jwt jwt) {
        return service.deposer(Long.valueOf(jwt.getSubject()), jalonId, fichier);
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
