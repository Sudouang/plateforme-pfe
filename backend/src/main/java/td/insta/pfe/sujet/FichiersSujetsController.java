package td.insta.pfe.sujet;

import java.io.IOException;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import td.insta.pfe.sujet.ExportSujetsService.Fichier;
import td.insta.pfe.sujet.ImportSujetsService.RapportImportSujets;

/** Import et export des sujets par le responsable de filière (US-18). Réservé au rôle RESPONSABLE. */
@RestController
@RequestMapping("/api/sujets")
public class FichiersSujetsController {

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExportSujetsService exports;
    private final ImportSujetsService imports;

    public FichiersSujetsController(ExportSujetsService exports, ImportSujetsService imports) {
        this.exports = exports;
        this.imports = imports;
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> excel(@AuthenticationPrincipal Jwt jwt) {
        return telechargement(exports.excel(utilisateur(jwt)), XLSX);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal Jwt jwt) {
        return telechargement(exports.pdf(utilisateur(jwt)), MediaType.APPLICATION_PDF);
    }

    @GetMapping("/import/modele")
    public ResponseEntity<byte[]> modele() {
        return telechargement(exports.modele(), XLSX);
    }

    /** Avec {@code simulation=true}, rien n'est créé : le rapport sert d'aperçu. */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RapportImportSujets importer(@RequestParam MultipartFile fichier,
            @RequestParam(defaultValue = "false") boolean simulation, @AuthenticationPrincipal Jwt jwt)
            throws IOException {
        return imports.importer(fichier.getBytes(), simulation, utilisateur(jwt));
    }

    private static ResponseEntity<byte[]> telechargement(Fichier f, MediaType type) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(f.nom()).build().toString())
                .body(f.contenu());
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
