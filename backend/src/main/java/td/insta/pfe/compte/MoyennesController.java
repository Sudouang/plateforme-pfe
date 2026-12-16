package td.insta.pfe.compte;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import td.insta.pfe.compte.MoyennesDtos.DemandeMoyenne;
import td.insta.pfe.compte.MoyennesDtos.MoyenneVue;
import td.insta.pfe.compte.MoyennesDtos.Moyennes;
import td.insta.pfe.compte.MoyennesDtos.RapportMoyennes;

/** Moyennes des étudiants d'une filière (US-23) : responsables de filière et administrateur. */
@RestController
@RequestMapping("/api/moyennes")
public class MoyennesController {

    private final MoyennesService service;

    public MoyennesController(MoyennesService service) {
        this.service = service;
    }

    @GetMapping("/{filiereId}")
    public Moyennes consulter(@PathVariable Long filiereId, @AuthenticationPrincipal Jwt jwt) {
        return service.consulter(Long.valueOf(jwt.getSubject()), filiereId);
    }

    @PutMapping("/{filiereId}/{etudiantId}")
    public MoyenneVue saisir(@PathVariable Long filiereId, @PathVariable Long etudiantId,
            @RequestBody DemandeMoyenne demande, @AuthenticationPrincipal Jwt jwt) {
        return service.saisir(Long.valueOf(jwt.getSubject()), filiereId, etudiantId, demande.moyenne());
    }

    /** En simulation, rien n'est enregistré : le rapport sert d'aperçu. */
    @PostMapping(path = "/{filiereId}/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RapportMoyennes importer(@PathVariable Long filiereId, @RequestParam MultipartFile fichier,
            @RequestParam(defaultValue = "false") boolean simulation, @AuthenticationPrincipal Jwt jwt)
            throws IOException {
        return service.importer(Long.valueOf(jwt.getSubject()), filiereId, fichier.getBytes(), simulation);
    }
}
