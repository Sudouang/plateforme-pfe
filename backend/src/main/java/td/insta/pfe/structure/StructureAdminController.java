package td.insta.pfe.structure;

import java.util.List;

import org.springframework.http.HttpStatus;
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

import jakarta.validation.Valid;
import td.insta.pfe.structure.StructureDtos.DemandeActivation;
import td.insta.pfe.structure.StructureDtos.DemandeDepartement;
import td.insta.pfe.structure.StructureDtos.DemandeFiliere;
import td.insta.pfe.structure.StructureDtos.DepartementVue;
import td.insta.pfe.structure.StructureDtos.FiliereVue;
import td.insta.pfe.structure.StructureDtos.PersonneVue;

/** Administration des départements et des filières (US-10) ; réservé au rôle ADMINISTRATEUR. */
@RestController
@RequestMapping("/api/admin")
public class StructureAdminController {

    private final StructureService service;

    public StructureAdminController(StructureService service) {
        this.service = service;
    }

    @GetMapping("/departements")
    public List<DepartementVue> departements() {
        return service.listerDepartements();
    }

    @PostMapping("/departements")
    @ResponseStatus(HttpStatus.CREATED)
    public DepartementVue creerDepartement(@Valid @RequestBody DemandeDepartement demande) {
        return service.creerDepartement(demande);
    }

    @PutMapping("/departements/{id}")
    public DepartementVue modifierDepartement(@PathVariable Long id, @Valid @RequestBody DemandeDepartement demande) {
        return service.modifierDepartement(id, demande);
    }

    @PatchMapping("/departements/{id}/activation")
    public DepartementVue activationDepartement(@PathVariable Long id, @RequestBody DemandeActivation demande) {
        return service.changerActivationDepartement(id, demande.actif());
    }

    @GetMapping("/filieres")
    public List<FiliereVue> filieres(@RequestParam(required = false) Long departementId) {
        return service.listerFilieres(departementId);
    }

    @PostMapping("/filieres")
    @ResponseStatus(HttpStatus.CREATED)
    public FiliereVue creerFiliere(@Valid @RequestBody DemandeFiliere demande) {
        return service.creerFiliere(demande);
    }

    @PutMapping("/filieres/{id}")
    public FiliereVue modifierFiliere(@PathVariable Long id, @Valid @RequestBody DemandeFiliere demande) {
        return service.modifierFiliere(id, demande);
    }

    @PatchMapping("/filieres/{id}/activation")
    public FiliereVue activationFiliere(@PathVariable Long id, @RequestBody DemandeActivation demande) {
        return service.changerActivationFiliere(id, demande.actif());
    }

    @GetMapping("/responsables-possibles")
    public List<PersonneVue> responsablesPossibles() {
        return service.responsablesPossibles();
    }
}
