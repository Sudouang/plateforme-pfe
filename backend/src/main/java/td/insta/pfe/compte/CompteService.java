package td.insta.pfe.compte;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.auth.MotDePasseService;
import td.insta.pfe.compte.CompteDtos.CompteVue;
import td.insta.pfe.compte.CompteDtos.DemandeCompte;
import td.insta.pfe.compte.CompteDtos.PageVue;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Gestion des comptes par l'administrateur (US-11, BF-26) : création, modification,
 * changement de rôle, désactivation. Un compte n'est jamais supprimé.
 */
@Service
@Transactional
public class CompteService {

    static final Set<Role> ROLES_ENSEIGNANT = EnumSet.of(Role.ENSEIGNANT, Role.RESPONSABLE);
    static final int CAPACITE_PAR_DEFAUT = 5;
    static final int TAILLE_MAX_PAGE = 100;

    /**
     * Pour l'empreinte du mot de passe provisoire : un secret aléatoire de 122 bits, jeté
     * aussitôt, ne peut pas être retrouvé par force brute ; le coût BCrypt minimal suffit et
     * évite ~90 ms par compte (60 s pour un import de 700 étudiants). Le mot de passe choisi
     * ensuite par la personne est haché au coût normal.
     */
    private static final PasswordEncoder ENCODEUR_PROVISOIRE = new BCryptPasswordEncoder(4);

    private final UtilisateurRepository utilisateurs;
    private final ProfilEtudiantRepository profilsEtudiants;
    private final ProfilEnseignantRepository profilsEnseignants;
    private final ProfilExterneRepository profilsExternes;
    private final FiliereRepository filieres;
    private final DepartementRepository departements;
    private final MotDePasseService motsDePasse;

    public CompteService(UtilisateurRepository utilisateurs, ProfilEtudiantRepository profilsEtudiants,
            ProfilEnseignantRepository profilsEnseignants, ProfilExterneRepository profilsExternes,
            FiliereRepository filieres, DepartementRepository departements, MotDePasseService motsDePasse) {
        this.utilisateurs = utilisateurs;
        this.profilsEtudiants = profilsEtudiants;
        this.profilsEnseignants = profilsEnseignants;
        this.profilsExternes = profilsExternes;
        this.filieres = filieres;
        this.departements = departements;
        this.motsDePasse = motsDePasse;
    }

    /** Recherche paginée, triée sur une colonne de {@link TriComptes} puis sur l'identifiant (US-69). */
    @Transactional(readOnly = true)
    public PageVue<CompteVue> rechercher(Role role, Boolean actif, String recherche, int page, int taille,
            TriComptes tri, Sort.Direction sens) {
        String motif = recherche == null || recherche.isBlank()
                ? null
                : "%" + recherche.trim().toLowerCase(Locale.ROOT) + "%";
        PageRequest pagination = PageRequest.of(Math.max(page, 0), Math.clamp(taille, 1, TAILLE_MAX_PAGE),
                tri.ordre(sens));
        Page<Utilisateur> resultat = utilisateurs.rechercher(role, actif, motif, pagination);

        List<Long> ids = resultat.getContent().stream().map(Utilisateur::getId).toList();
        Map<Long, ProfilEtudiant> etudiants = profilsEtudiants.findByIdIn(ids).stream()
                .collect(Collectors.toMap(ProfilEtudiant::getId, Function.identity()));
        Map<Long, ProfilEnseignant> enseignants = profilsEnseignants.findByIdIn(ids).stream()
                .collect(Collectors.toMap(ProfilEnseignant::getId, Function.identity()));
        Map<Long, ProfilExterne> externes = profilsExternes.findByIdIn(ids).stream()
                .collect(Collectors.toMap(ProfilExterne::getId, Function.identity()));

        List<CompteVue> contenu = resultat.getContent().stream()
                .map(u -> CompteVue.de(u, etudiants.get(u.getId()), enseignants.get(u.getId()),
                        externes.get(u.getId())))
                .toList();
        return new PageVue<>(contenu, resultat.getTotalElements(), resultat.getNumber(), resultat.getSize());
    }

    public CompteVue creer(DemandeCompte demande) {
        String email = Utilisateur.normaliserEmail(demande.email());
        if (utilisateurs.existsByEmail(email)) {
            throw conflit("Un compte utilise déjà l'adresse " + email + ".");
        }
        ProfilValide profil = validerProfil(demande, null);
        // Mot de passe aléatoire jamais communiqué : la personne définit le sien par le lien
        // d'activation envoyé par e-mail (US-09).
        Utilisateur u = utilisateurs.save(new Utilisateur(demande.nom(), demande.prenom(), email,
                ENCODEUR_PROVISOIRE.encode(UUID.randomUUID().toString()), demande.role()));
        motsDePasse.inviter(u);
        return enregistrerProfil(u, profil);
    }

    public CompteVue modifier(Long id, DemandeCompte demande, Long idAdministrateur) {
        Utilisateur u = utilisateur(id);
        String email = Utilisateur.normaliserEmail(demande.email());
        if (utilisateurs.existsByEmailAndIdNot(email, id)) {
            throw conflit("Un compte utilise déjà l'adresse " + email + ".");
        }
        if (u.getRole() != demande.role()) {
            verifierChangementDeRole(u, demande.role(), idAdministrateur);
        }
        ProfilValide profil = validerProfil(demande, id);
        u.modifierIdentite(demande.nom(), demande.prenom(), email);
        u.changerRole(demande.role());
        return enregistrerProfil(u, profil);
    }

    public CompteVue changerActivation(Long id, boolean actif, Long idAdministrateur) {
        Utilisateur u = utilisateur(id);
        if (!actif) {
            if (u.getId().equals(idAdministrateur)) {
                throw conflit("Vous ne pouvez pas désactiver votre propre compte.");
            }
            verifierAucuneFiliereResponsable(u, "désactiver ce compte");
            u.desactiver();
        } else {
            u.activer();
        }
        return vue(u);
    }

    /** Renvoie le lien d'activation (e-mail perdu ou lien expiré). */
    public void renvoyerInvitation(Long id) {
        Utilisateur u = utilisateur(id);
        if (!u.isActif()) {
            throw conflit("Réactivez d'abord ce compte.");
        }
        motsDePasse.inviter(u);
    }

    @Transactional(readOnly = true)
    public CompteVue lire(Long id) {
        return vue(utilisateur(id));
    }

    // ---------- Règles ----------

    private void verifierChangementDeRole(Utilisateur u, Role nouveau, Long idAdministrateur) {
        if (u.getId().equals(idAdministrateur)) {
            throw conflit("Vous ne pouvez pas changer votre propre rôle.");
        }
        if (ROLES_ENSEIGNANT.contains(u.getRole()) && !ROLES_ENSEIGNANT.contains(nouveau)) {
            verifierAucuneFiliereResponsable(u, "lui retirer le rôle d'enseignant");
        }
    }

    private void verifierAucuneFiliereResponsable(Utilisateur u, String action) {
        List<Filiere> responsable = filieres.findByResponsableIdAndActifTrue(u.getId());
        if (!responsable.isEmpty()) {
            String noms = responsable.stream().map(Filiere::getNom).collect(Collectors.joining(", "));
            throw conflit("Ce compte est responsable de : " + noms
                    + ". Désignez un autre responsable avant de " + action + ".");
        }
    }

    /** Vérifie les champs du profil demandés par le rôle. */
    private ProfilValide validerProfil(DemandeCompte d, Long idCompte) {
        if (d.role() == Role.ETUDIANT) {
            if (d.matricule() == null || d.matricule().isBlank() || d.filiereId() == null) {
                throw invalide("Un étudiant doit avoir un matricule et une filière.");
            }
            String matricule = ProfilEtudiant.normaliserMatricule(d.matricule());
            boolean pris = idCompte == null
                    ? profilsEtudiants.existsByMatricule(matricule)
                    : profilsEtudiants.existsByMatriculeAndIdNot(matricule, idCompte);
            if (pris) {
                throw conflit("Le matricule " + matricule + " est déjà attribué.");
            }
            Filiere f = filieres.findById(d.filiereId()).filter(Filiere::isActif)
                    .orElseThrow(() -> invalide("Choisissez une filière active."));
            return new ProfilValide(matricule, f, null, null, 0, null, null);
        }
        if (ROLES_ENSEIGNANT.contains(d.role())) {
            if (d.departementId() == null) {
                throw invalide("Un enseignant doit être rattaché à un département.");
            }
            Departement dep = departements.findById(d.departementId()).filter(Departement::isActif)
                    .orElseThrow(() -> invalide("Choisissez un département actif."));
            int capacite = d.capaciteEncadrement() == null ? CAPACITE_PAR_DEFAUT : d.capaciteEncadrement();
            return new ProfilValide(null, null, d.grade(), dep, capacite, null, null);
        }
        if (d.role() == Role.ENCADRANT_EXTERNE) {
            if (d.entreprise() == null || d.entreprise().isBlank()) {
                throw invalide("Un encadrant externe doit indiquer son entreprise.");
            }
            return new ProfilValide(null, null, null, null, 0, d.entreprise(), d.fonction());
        }
        return ProfilValide.AUCUN;
    }

    /** Remplace le profil du compte par celui qui correspond à son rôle. */
    private CompteVue enregistrerProfil(Utilisateur u, ProfilValide p) {
        ProfilEtudiant etudiant = profilsEtudiants.findById(u.getId()).orElse(null);
        ProfilEnseignant enseignant = profilsEnseignants.findById(u.getId()).orElse(null);

        if (p.filiere() != null) {
            if (etudiant == null) {
                etudiant = profilsEtudiants.save(new ProfilEtudiant(u, p.matricule(), p.filiere()));
            } else {
                etudiant.modifier(p.matricule(), p.filiere());
            }
        } else if (etudiant != null) {
            profilsEtudiants.delete(etudiant);
            etudiant = null;
        }

        if (p.departement() != null) {
            if (enseignant == null) {
                enseignant = profilsEnseignants.save(
                        new ProfilEnseignant(u, p.grade(), p.departement(), p.capacite()));
            } else {
                enseignant.modifier(p.grade(), p.departement(), p.capacite());
            }
        } else if (enseignant != null) {
            profilsEnseignants.delete(enseignant);
            enseignant = null;
        }

        ProfilExterne externe = profilsExternes.findById(u.getId()).orElse(null);
        if (p.entreprise() != null) {
            if (externe == null) {
                externe = profilsExternes.save(new ProfilExterne(u, p.entreprise(), p.fonction()));
            } else {
                externe.modifier(p.entreprise(), p.fonction());
            }
        } else if (externe != null) {
            profilsExternes.delete(externe);
            externe = null;
        }
        return CompteVue.de(u, etudiant, enseignant, externe);
    }

    private CompteVue vue(Utilisateur u) {
        return CompteVue.de(u, profilsEtudiants.findById(u.getId()).orElse(null),
                profilsEnseignants.findById(u.getId()).orElse(null),
                profilsExternes.findById(u.getId()).orElse(null));
    }

    private Utilisateur utilisateur(Long id) {
        return utilisateurs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable."));
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record ProfilValide(String matricule, Filiere filiere, String grade, Departement departement,
            int capacite, String entreprise, String fonction) {
        static final ProfilValide AUCUN = new ProfilValide(null, null, null, null, 0, null, null);
    }
}
