package td.insta.pfe.soutenance;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.soutenance.JuresDtos.DemandeJures;
import td.insta.pfe.soutenance.JuresDtos.JureVue;
import td.insta.pfe.soutenance.JuresDtos.JuresFiliere;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Jurés autorisés d'une filière pour l'année active (US-75, H-21 : choix provisoire de l'étudiant, à
 * confirmer auprès de l'INSTA), gérés par le responsable de la filière ou l'administrateur. Tant que
 * la liste n'est pas enregistrée, l'écran propose les enseignants du département de la filière.
 */
@Service
@Transactional
public class JuresAutorisesService {

    /** Un président et un rapporteur, distincts de l'encadrant. */
    static final int MINIMUM = 2;

    private static final List<Role> ROLES_JURES = List.of(Role.ENSEIGNANT, Role.RESPONSABLE);

    private final ListeJuresRepository listes;
    private final UtilisateurRepository utilisateurs;
    private final ProfilEnseignantRepository profils;
    private final ProjetRepository projets;
    private final AnneeUniversitaireRepository annees;
    private final PerimetreFilieres perimetre;

    public JuresAutorisesService(ListeJuresRepository listes, UtilisateurRepository utilisateurs,
            ProfilEnseignantRepository profils, ProjetRepository projets, AnneeUniversitaireRepository annees,
            PerimetreFilieres perimetre) {
        this.listes = listes;
        this.utilisateurs = utilisateurs;
        this.profils = profils;
        this.projets = projets;
        this.annees = annees;
        this.perimetre = perimetre;
    }

    @Transactional(readOnly = true)
    public JuresFiliere lire(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        return vue(filiere, anneeActive());
    }

    public JuresFiliere enregistrer(Long utilisateurId, Long filiereId, DemandeJures demande) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = anneeActive();
        Optional<ListeJures> existante = listes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId());
        Set<Long> deja = existante.map(ListeJures::ids).orElse(Set.of());
        Map<Long, Utilisateur> trouves = utilisateurs.findAllById(demande.jures()).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        Set<Utilisateur> choisis = new HashSet<>();
        for (Long id : demande.jures()) {
            Utilisateur u = trouves.get(id);
            if (u == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Un des jurés choisis est introuvable.");
            }
            // Un juré devenu inactif, ou qui a changé de rôle, peut rester dans la liste ; on ne peut
            // pas en ajouter un nouveau (H-21).
            if (!deja.contains(id) && !peutSieger(u)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, PlanningDtos.nom(u)
                        + " n'est pas un enseignant actif de l'INSTA : il ne peut pas être ajouté aux jurés.");
            }
            choisis.add(u);
        }
        if (choisis.stream().filter(JuresAutorisesService::peutSieger).count() < MINIMUM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choisissez au moins " + MINIMUM + " jurés actifs : un président et un rapporteur.");
        }
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (existante.isPresent()) {
            existante.get().remplacer(choisis, auteur);
            listes.flush();
        } else {
            creer(filiere, annee, choisis, auteur);
        }
        return vue(filiere, annee);
    }

    /** Deux premiers enregistrements simultanés : le second se heurte à l'unicité (filière, année). */
    private void creer(Filiere filiere, AnneeUniversitaire annee, Set<Utilisateur> choisis, Utilisateur auteur) {
        try {
            listes.saveAndFlush(new ListeJures(filiere, annee, choisis, auteur));
        } catch (DataIntegrityViolationException e) {
            // Sans la cause : GestionnaireErreurs la reconnaîtrait et répondrait son message général.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La liste des jurés de " + filiere.getCode()
                    + " vient d'être enregistrée par quelqu'un d'autre : rechargez la page pour voir son état actuel.");
        }
    }

    /**
     * Les jurés autorisés de la filière qui peuvent siéger aujourd'hui (actifs, enseignant ou
     * responsable), dans l'ordre du nom ; vide si la liste n'est pas enregistrée. Lu deux fois par la
     * génération du planning : avant le calcul et avant l'enregistrement.
     */
    @Transactional(readOnly = true)
    public Optional<List<Utilisateur>> juresActifs(Long filiereId, Long anneeId) {
        return listes.findByFiliereIdAndAnneeId(filiereId, anneeId).map(liste -> {
            Set<Long> ids = liste.ids();
            return utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(ROLES_JURES).stream()
                    .filter(u -> ids.contains(u.getId())).toList();
        });
    }

    @Transactional(readOnly = true)
    public Optional<ListeJures> liste(Long filiereId, Long anneeId) {
        return listes.findByFiliereIdAndAnneeId(filiereId, anneeId);
    }

    private JuresFiliere vue(Filiere filiere, AnneeUniversitaire annee) {
        Optional<ListeJures> liste = listes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId());
        Map<Long, Utilisateur> candidats = new LinkedHashMap<>();
        utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(ROLES_JURES)
                .forEach(u -> candidats.put(u.getId(), u));
        // Les jurés de la liste qui ne peuvent plus siéger restent affichés, « inactifs ».
        liste.ifPresent(l -> l.getJures().stream()
                .sorted(Comparator.comparing(Utilisateur::getNom).thenComparing(Utilisateur::getPrenom))
                .forEach(u -> candidats.putIfAbsent(u.getId(), u)));
        Map<Long, ProfilEnseignant> parPersonne = profils.findByIdIn(candidats.keySet()).stream()
                .collect(Collectors.toMap(ProfilEnseignant::getId, Function.identity()));
        List<Projet> aSoutenir = projets.deLaFiliere(filiere.getId(), annee.getId()).stream()
                .filter(p -> p.getEtat() != EtatProjet.ABANDONNE).toList();
        Set<Long> encadrants = aSoutenir.stream().map(p -> p.getEncadrant().getId()).collect(Collectors.toSet());
        boolean externe = aSoutenir.stream().anyMatch(p -> p.getEncadrant().getRole() == Role.ENCADRANT_EXTERNE);
        Long departement = filiere.getDepartement().getId();

        List<JureVue> jures = candidats.values().stream().map(u -> {
            ProfilEnseignant profil = parPersonne.get(u.getId());
            boolean du = profil != null && profil.getDepartement().getId().equals(departement);
            boolean autorise = liste.map(l -> l.ids().contains(u.getId())).orElse(du && peutSieger(u));
            return new JureVue(u.getId(), PlanningDtos.nom(u), profil == null ? null : profil.getDepartement().getNom(),
                    du, encadrants.contains(u.getId()), peutSieger(u), autorise);
        }).sorted(Comparator.comparing((JureVue j) -> !j.duDepartement())
                .thenComparing(j -> j.departement() == null ? "\uffff" : j.departement())).toList();
        return new JuresFiliere(filiere.getId(), filiere.getCode(), filiere.getNom(),
                filiere.getDepartement().getNom(), liste.isPresent(),
                liste.map(ListeJures::getDateModification).orElse(null),
                liste.map(l -> PlanningDtos.nom(l.getAuteur())).orElse(null), externe, MINIMUM, jures);
    }

    private static boolean peutSieger(Utilisateur u) {
        return u.isActif() && ROLES_JURES.contains(u.getRole());
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }
}
