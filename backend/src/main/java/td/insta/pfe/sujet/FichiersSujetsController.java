package td.insta.pfe.sujet;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

import td.insta.pfe.sujet.ImportSujetsService.RapportImportSujets;

/** Import et export des sujets par le responsable de filière (US-18). Réservé au rôle RESPONSABLE. */
@RestController
@RequestMapping("/api/sujets")
public class FichiersSujetsController {

    private static final Logger LOG = LoggerFactory.getLogger(FichiersSujetsController.class);

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ExportSujetsService exports;
    private final ImportSujetsService imports;
    private final SujetsProchesService proches;

    public FichiersSujetsController(ExportSujetsService exports, ImportSujetsService imports,
            SujetsProchesService proches) {
        this.proches = proches;
        this.exports = exports;
        this.imports = imports;
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> excel(@AuthenticationPrincipal Jwt jwt) {
        return exports.excel(utilisateur(jwt)).telechargement(XLSX);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal Jwt jwt) {
        return exports.pdf(utilisateur(jwt)).telechargement(MediaType.APPLICATION_PDF);
    }

    @GetMapping("/import/modele")
    public ResponseEntity<byte[]> modele() {
        return exports.modele().telechargement(XLSX);
    }

    /** Avec {@code simulation=true}, rien n'est créé : le rapport sert d'aperçu. */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RapportImportSujets importer(@RequestParam MultipartFile fichier,
            @RequestParam(defaultValue = "false") boolean simulation, @AuthenticationPrincipal Jwt jwt)
            throws IOException {
        RapportImportSujets rapport = imports.importer(fichier.getBytes(), simulation, utilisateur(jwt));
        return simulation && rapport.erreurs().isEmpty() ? comparer(rapport, utilisateur(jwt)) : rapport;
    }

    /** US-57 : la comparaison aide à décider ; si elle échoue, l'import reste possible. */
    private RapportImportSujets comparer(RapportImportSujets rapport, Long responsableId) {
        try {
            return rapport.avec(proches.desLignes(rapport.sujets(), responsableId));
        } catch (RuntimeException e) {
            LOG.warn("Import de sujets : la comparaison avec les autres sujets a échoué.", e);
            return rapport;
        }
    }

    private static Long utilisateur(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
