package td.insta.pfe.structure;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.structure.StructureDtos.DemandeDepartement;
import td.insta.pfe.structure.StructureDtos.DemandeFiliere;
import td.insta.pfe.structure.StructureDtos.DepartementVue;
import td.insta.pfe.structure.StructureDtos.FiliereVue;
import td.insta.pfe.structure.StructureDtos.PersonneVue;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Règles de gestion des départements et des filières (US-10, BF-26).
 * <ul>
 * <li>les codes sont uniques ;</li>
 * <li>désactiver un département désactive ses filières ;</li>
 * <li>une filière ne peut être créée ou réactivée que dans un département actif ;</li>
 * <li>le responsable d'une filière est un enseignant actif (rôle ENSEIGNANT ou RESPONSABLE).</li>
 * </ul>
 */
@Service
@Transactional
public class StructureService {

    static final Set<Role> ROLES_RESPONSABLE = EnumSet.of(Role.ENSEIGNANT, Role.RESPONSABLE);

    private final DepartementRepository departements;
    private final FiliereRepository filieres;
    private final UtilisateurRepository utilisateurs;

    public StructureService(DepartementRepository departements, FiliereRepository filieres,
            UtilisateurRepository utilisateurs) {
        this.departements = departements;
        this.filieres = filieres;
        this.utilisateurs = utilisateurs;
    }

    // ---------- Départements ----------

    @Transactional(readOnly = true)
    public List<DepartementVue> listerDepartements() {
        Map<Long, Long> compte = filieres.compterParDepartement().stream()
                .collect(Collectors.toMap(l -> (Long) l[0], l -> (Long) l[1]));
        return departements.findAllByOrderByNomAsc().stream()
                .map(d -> DepartementVue.de(d, compte.getOrDefault(d.getId(), 0L)))
                .toList();
    }

    public DepartementVue creerDepartement(DemandeDepartement demande) {
        if (departements.existsByCode(Codes.normaliser(demande.code()))) {
            throw conflit("Un département porte déjà le code " + Codes.normaliser(demande.code()) + ".");
        }
        return DepartementVue.de(departements.save(new Departement(demande.code(), demande.nom())), 0);
    }

    public DepartementVue modifierDepartement(Long id, DemandeDepartement demande) {
        Departement d = departement(id);
        if (departements.existsByCodeAndIdNot(Codes.normaliser(demande.code()), id)) {
            throw conflit("Un département porte déjà le code " + Codes.normaliser(demande.code()) + ".");
        }
        d.modifier(demande.code(), demande.nom());
        return DepartementVue.de(d, filieres.findByDepartementIdOrderByNomAsc(id).size());
    }

    public DepartementVue changerActivationDepartement(Long id, boolean actif) {
        Departement d = departement(id);
        d.changerActivation(actif);
        if (!actif) {
            filieres.findByDepartementIdAndActifTrue(id).forEach(f -> f.changerActivation(false));
        }
        return DepartementVue.de(d, filieres.findByDepartementIdOrderByNomAsc(id).size());
    }

    // ---------- Filières ----------

    @Transactional(readOnly = true)
    public List<FiliereVue> listerFilieres(Long departementId) {
        List<Filiere> liste = departementId == null
                ? filieres.findAllByOrderByNomAsc()
                : filieres.findByDepartementIdOrderByNomAsc(departementId);
        return liste.stream().map(FiliereVue::de).toList();
    }

    public FiliereVue creerFiliere(DemandeFiliere demande) {
        if (filieres.existsByCode(Codes.normaliser(demande.code()))) {
            throw conflit("Une filière porte déjà le code " + Codes.normaliser(demande.code()) + ".");
        }
        Departement d = departementActif(demande.departementId());
        Filiere f = new Filiere(demande.code(), demande.nom(), demande.niveau(), d,
                responsable(demande.responsableId()));
        return FiliereVue.de(filieres.save(f));
    }

    public FiliereVue modifierFiliere(Long id, DemandeFiliere demande) {
        Filiere f = filiere(id);
        if (filieres.existsByCodeAndIdNot(Codes.normaliser(demande.code()), id)) {
            throw conflit("Une filière porte déjà le code " + Codes.normaliser(demande.code()) + ".");
        }
        Departement d = demande.departementId().equals(f.getDepartement().getId())
                ? f.getDepartement()
                : departementActif(demande.departementId());
        f.modifier(demande.code(), demande.nom(), demande.niveau(), d, responsable(demande.responsableId()));
        return FiliereVue.de(f);
    }

    public FiliereVue changerActivationFiliere(Long id, boolean actif) {
        Filiere f = filiere(id);
        if (actif && !f.getDepartement().isActif()) {
            throw conflit("Réactivez d'abord le département " + f.getDepartement().getNom() + ".");
        }
        f.changerActivation(actif);
        return FiliereVue.de(f);
    }

    /** Enseignants actifs pouvant être nommés responsables de filière. */
    @Transactional(readOnly = true)
    public List<PersonneVue> responsablesPossibles() {
        return utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(ROLES_RESPONSABLE).stream()
                .map(PersonneVue::de)
                .toList();
    }

    // ---------- Outils ----------

    private Departement departement(Long id) {
        return departements.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Département introuvable."));
    }

    private Departement departementActif(Long id) {
        Departement d = departements.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Département introuvable."));
        if (!d.isActif()) {
            throw conflit("Le département " + d.getNom() + " est désactivé.");
        }
        return d;
    }

    private Filiere filiere(Long id) {
        return filieres.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Filière introuvable."));
    }

    private Utilisateur responsable(Long id) {
        if (id == null) {
            return null;
        }
        return utilisateurs.findById(id)
                .filter(u -> u.isActif() && ROLES_RESPONSABLE.contains(u.getRole()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Le responsable doit être un enseignant actif."));
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
