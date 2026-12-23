package td.insta.pfe.compte;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import td.insta.pfe.compte.CompteDtos.CompteVue;
import td.insta.pfe.compte.CompteDtos.DemandeActivation;
import td.insta.pfe.compte.CompteDtos.DemandeCompte;
import td.insta.pfe.compte.CompteDtos.PageVue;
import td.insta.pfe.compte.ImportDtos.RapportImport;
import td.insta.pfe.utilisateur.Role;

/** Gestion des comptes et des rôles (US-11) ; réservé au rôle ADMINISTRATEUR. */
@RestController
@RequestMapping("/api/admin/utilisateurs")
public class CompteAdminController {

    private final CompteService service;
    private final ImportEtudiantsService imports;

    public CompteAdminController(CompteService service, ImportEtudiantsService imports) {
        this.service = service;
        this.imports = imports;
    }

    /**
     * Import d'étudiants depuis un CSV (US-12). Avec {@code simulation=true}, rien n'est créé :
     * le rapport sert d'aperçu. Sinon les comptes ne sont créés que si aucune ligne n'est en erreur.
     */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RapportImport importer(@RequestParam MultipartFile fichier,
            @RequestParam(defaultValue = "false") boolean simulation) throws IOException {
        return imports.importer(fichier.getBytes(), simulation);
    }

    @GetMapping
    public PageVue<CompteVue> rechercher(@RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean actif,
            @RequestParam(required = false) String recherche,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int taille,
            @RequestParam(required = false) String tri,
            @RequestParam(required = false) String sens) {
        return service.rechercher(role, actif, recherche, page, taille, TriComptes.lire(tri), TriComptes.sens(sens));
    }

    @GetMapping("/{id}")
    public CompteVue lire(@PathVariable Long id) {
        return service.lire(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CompteVue creer(@Valid @RequestBody DemandeCompte demande) {
        return service.creer(demande);
    }

    @PutMapping("/{id}")
    public CompteVue modifier(@PathVariable Long id, @Valid @RequestBody DemandeCompte demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.modifier(id, demande, Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{id}/invitation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void renvoyerInvitation(@PathVariable Long id) {
        service.renvoyerInvitation(id);
    }

    @PatchMapping("/{id}/activation")
    public CompteVue activation(@PathVariable Long id, @RequestBody DemandeActivation demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.changerActivation(id, demande.actif(), Long.valueOf(jwt.getSubject()));
    }
}
