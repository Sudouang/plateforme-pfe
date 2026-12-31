package td.insta.pfe.reprise;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import td.insta.pfe.affectation.AffectationRepository;
import td.insta.pfe.affectation.AffectationService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.InvitationRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.binome.StatutInvitation;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.compte.ProfilExterneRepository;
import td.insta.pfe.evaluation.NoteRepository;
import td.insta.pfe.evaluation.ValidationNotesRepository;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reprise.RepriseDtos.Confirmation;
import td.insta.pfe.reprise.RepriseDtos.EncadrantPossible;
import td.insta.pfe.reprise.RepriseDtos.Membre;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.PlanningRepository;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.soutenance.SoutenanceRepository;
import td.insta.pfe.soutenance.StatutSoutenance;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.ListeVoeuxRepository;

/**
 * Les règles de la reprise d'un projet (US-80) : ce qui l'empêche, et ce que le responsable doit
 * confirmer. La page et l'enregistrement s'en servent tous les deux, pour dire la même chose.
 *
 * <p>« Déjà soutenu » veut dire que les résultats sont publiés : une note seule ne suffit pas.
 */
@Component
class ExamenReprise {

    private static final List<Role> ENCADRANTS = List.of(Role.ENSEIGNANT, Role.RESPONSABLE, Role.ENCADRANT_EXTERNE);

    private final ProjetRepository projets;
    private final SoutenanceRepository soutenances;
    private final NoteRepository notes;
    private final ValidationNotesRepository validations;
    private final PlanningRepository plannings;
    private final GroupeRepository groupes;
    private final InvitationRepository invitations;
    private final ListeVoeuxRepository listes;
    private final AffectationRepository affectations;
    private final AffectationService affectation;
    private final ProfilEtudiantRepository profils;
    private final ProfilExterneRepository externes;
    private final UtilisateurRepository utilisateurs;
    private final Clock horloge;

    ExamenReprise(ProjetRepository projets, SoutenanceRepository soutenances, NoteRepository notes,
            ValidationNotesRepository validations, PlanningRepository plannings, GroupeRepository groupes,
            InvitationRepository invitations, ListeVoeuxRepository listes, AffectationRepository affectations,
            AffectationService affectation, ProfilEtudiantRepository profils, ProfilExterneRepository externes,
            UtilisateurRepository utilisateurs, Clock horloge) {
        this.projets = projets;
        this.soutenances = soutenances;
        this.notes = notes;
        this.validations = validations;
        this.plannings = plannings;
        this.groupes = groupes;
        this.invitations = invitations;
        this.listes = listes;
        this.affectations = affectations;
        this.affectation = affectation;
        this.profils = profils;
        this.externes = externes;
        this.utilisateurs = utilisateurs;
        this.horloge = horloge;
    }

    // ---------- Le projet ----------

    /** Ce qui empêche de reprendre ce projet, ou ce qu'il faut confirmer ; les deux null si rien. */
    record Etat(String refus, Confirmation confirmation) {
    }

    Etat projet(Projet p) {
        AnneeUniversitaire annee = p.getGroupe().getAnnee();
        Soutenance s = soutenances.findByProjetId(p.getId())
                .filter(x -> x.getStatut() == StatutSoutenance.PLANIFIEE).orElse(null);
        if (s == null) {
            return new Etat(null, null);
        }
        if (validations.existsBySoutenanceIdAndActiveTrueAndPublieeLeIsNotNull(s.getId())) {
            return new Etat("Les résultats de ce projet sont publiés : il est déjà soutenu.", null);
        }
        String date = Formats.date(s.getCreneau().getDate());
        if (!s.estCommencee(horloge.instant())) {
            return new Etat("La soutenance de ce projet est encore prévue le " + date + ", dans le planning de "
                    + annee.getLibelle() + ".", null);
        }
        if (!notes.existsByMembreSoutenanceId(s.getId())) {
            return new Etat(null, new Confirmation("SANS_NOTE", "La soutenance était prévue le " + date
                    + " et aucune note n'a été saisie : vous confirmez que le projet n'a pas été soutenu."));
        }
        if (!annee.isArchivee()) {
            return new Etat("Des notes ont été données à ce projet et l'année " + annee.getLibelle()
                    + " n'est pas archivée : terminez l'évaluation, ou demandez à l'administrateur d'archiver l'année.",
                    null);
        }
        return new Etat(null, new Confirmation("NOTES_SANS_RESULTAT", "Des notes ont été données en "
                + annee.getLibelle() + ", mais aucun résultat n'a été publié et l'année est archivée : ces notes ne "
                + "compteront pas."));
    }

    // ---------- Les étudiants ----------

    /**
     * Faux si l'étudiant a un projet plus récent, ou déjà un projet cette année, ou un sujet dans une affectation
     * pas encore publiée : il n'attend pas celui-ci.
     */
    boolean attend(Projet p, Utilisateur etudiant, AnneeUniversitaire active) {
        return plusRecent(p, etudiant, active).isEmpty() && groupes.deLEtudiant(etudiant.getId(), active.getId())
                .filter(g -> projets.findByGroupeId(g.getId()).isPresent()
                        || affectations.existsByGroupeIdAndSujetIsNotNull(g.getId())).isEmpty();
    }

    private Optional<Projet> plusRecent(Projet p, Utilisateur etudiant, AnneeUniversitaire active) {
        return projets.passesDe(etudiant.getId(), p.getGroupe().getFiliere().getId(), active.getDateDebut()).stream()
                .findFirst().filter(r -> !r.getId().equals(p.getId()));
    }

    Membre membre(Projet p, MembreGroupe m, AnneeUniversitaire active) {
        Utilisateur e = m.getEtudiant();
        ProfilEtudiant profil = profils.findById(e.getId()).orElse(null);
        String matricule = profil == null ? null : profil.getMatricule();
        String refus = refus(p, e, profil, active);
        return new Membre(e.getId(), AffectationService.nomComplet(e), matricule, refus,
                refus == null ? pertes(e, active) : null);
    }

    private String refus(Projet p, Utilisateur e, ProfilEtudiant profil, AnneeUniversitaire active) {
        String personnel = refusPersonnel(p, e, profil, active);
        return personnel != null ? personnel : refusCetteAnnee(p, e, p.getGroupe().getFiliere(), active);
    }

    /** Ce qui ne dépend que de l'étudiant : son compte, sa filière, ses autres projets passés. */
    private String refusPersonnel(Projet p, Utilisateur e, ProfilEtudiant profil, AnneeUniversitaire active) {
        String nom = AffectationService.nomComplet(e);
        if (!e.isActif()) {
            return compteDesactive(nom);
        }
        Filiere filiere = p.getGroupe().getFiliere();
        if (profil == null || !profil.getFiliere().getId().equals(filiere.getId())) {
            return nom + " n'est plus inscrit en " + filiere.getCode() + ".";
        }
        Projet recent = plusRecent(p, e, active).orElse(null);
        if (recent != null) {
            return nom + " a un projet plus récent, de " + recent.getGroupe().getAnnee().getLibelle() + ".";
        }
        return null;
    }

    private static String compteDesactive(String nom) {
        return "Le compte de " + nom + " est désactivé : demandez à l'administrateur de le réactiver.";
    }

    /** Un étudiant qui continue un projet commencé avant la plateforme : les mêmes règles, sans ancien projet. */
    Membre nouveau(ProfilEtudiant profil, AnneeUniversitaire active) {
        Utilisateur e = profil.getUtilisateur();
        String nom = AffectationService.nomComplet(e);
        Projet passe = projets.passesDe(e.getId(), profil.getFiliere().getId(), active.getDateDebut()).stream()
                .findFirst().orElse(null);
        String refus;
        if (!e.isActif()) {
            refus = compteDesactive(nom);
        } else if (passe != null) {
            refus = nom + " a déjà un projet dans la plateforme, de " + passe.getGroupe().getAnnee().getLibelle() + ".";
        } else {
            refus = refusCetteAnnee(null, e, profil.getFiliere(), active);
        }
        return new Membre(e.getId(), nom, profil.getMatricule(), refus, refus == null ? pertes(e, active) : null);
    }

    /** Ce que l'étudiant a déjà cette année ; {@code p} : le projet à reprendre, null s'il est antérieur. */
    private String refusCetteAnnee(Projet p, Utilisateur e, Filiere filiere, AnneeUniversitaire active) {
        String nom = AffectationService.nomComplet(e);
        Groupe groupe = groupes.deLEtudiant(e.getId(), active.getId()).orElse(null);
        if (groupe == null) {
            return null;
        }
        Projet actuel = projets.findByGroupeId(groupe.getId()).orElse(null);
        if (actuel != null) {
            boolean dejaRepris = p != null && actuel.getOrigine() != null && actuel.getOrigine().getId().equals(p.getId());
            return nom + (dejaRepris ? " a déjà repris ce projet." : " a déjà un projet cette année.");
        }
        if (groupe.estComplet() && (p == null || !reprenable(p, groupe, active))) {
            return "Un binôme est déjà formé cette année : " + Journal.noms(groupe) + ".";
        }
        if (affectations.existsByGroupeId(groupe.getId())) {
            return nom + " figure déjà dans le résultat de l'affectation de " + filiere.getCode()
                    + ". Si elle n'est pas publiée, rouvrir les vœux l'efface ; sinon, donnez-lui un sujet sur la page "
                    + "« Affectation ».";
        }
        return null;
    }

    /** Ce binôme de l'année est-il formé des deux étudiants du projet, sans que rien n'empêche l'un ou l'autre ? */
    private boolean reprenable(Projet p, Groupe binome, AnneeUniversitaire active) {
        return ids(binome).equals(ids(p.getGroupe())) && binome.getMembres().stream().map(MembreGroupe::getEtudiant)
                .allMatch(e -> refusPersonnel(p, e, profils.findById(e.getId()).orElse(null), active) == null);
    }

    private static Set<Long> ids(Groupe g) {
        return g.getMembres().stream().map(m -> m.getEtudiant().getId()).collect(Collectors.toSet());
    }

    /**
     * Les deux étudiants ont déjà formé leur binôme cette année : la reprise le remplace, à deux seulement. Ce
     * qu'il faut confirmer, ou vide si ce n'est pas le cas ; les refus sont ceux des membres.
     */
    Optional<Confirmation> binomeRemplace(Projet p, AnneeUniversitaire active) {
        return groupes.deLEtudiant(p.getGroupe().getMembres().getFirst().getEtudiant().getId(), active.getId())
                .filter(g -> g.estComplet() && projets.findByGroupeId(g.getId()).isEmpty()
                        && reprenable(p, g, active))
                .map(g -> {
                    int voeux = nombreDeVoeux(g);
                    String perdus = switch (voeux) {
                        case 0 -> ".";
                        case 1 -> ", et son vœu sera perdu.";
                        default -> ", et ses " + voeux + " vœux seront perdus.";
                    };
                    return new Confirmation("BINOME:" + g.getId() + ":" + voeux, "Le binôme formé cette année par "
                            + Journal.noms(g) + " sera remplacé par le groupe qui reprend le projet" + perdus);
                });
    }

    private int nombreDeVoeux(Groupe g) {
        return listes.findByGroupeId(g.getId()).map(l -> l.getVoeux().size()).orElse(0);
    }

    /** Ce que l'étudiant perd : le groupe qu'il a ouvert seul cette année et ses invitations. */
    private Confirmation pertes(Utilisateur e, AnneeUniversitaire active) {
        List<String> perdus = new ArrayList<>();
        int voeux = 0;
        String invite = "";
        Groupe groupe = groupes.deLEtudiant(e.getId(), active.getId()).orElse(null);
        // Un binôme complet se confirme une seule fois, pour les deux : voir binomeRemplace.
        if (groupe != null && !groupe.estComplet()) {
            voeux = nombreDeVoeux(groupe);
            if (voeux > 0) {
                perdus.add(voeux == 1 ? "son vœu" : "ses " + voeux + " vœux");
            }
            Utilisateur destinataire = invitations.findByGroupeIdAndStatut(groupe.getId(), StatutInvitation.EN_ATTENTE)
                    .map(i -> i.getInvite()).orElse(null);
            if (destinataire != null) {
                invite = destinataire.getId().toString();
                perdus.add("son invitation à " + AffectationService.nomComplet(destinataire));
            }
        }
        int recues = invitations.recues(e.getId(), active.getId()).size();
        if (recues > 0) {
            perdus.add(recues == 1 ? "l'invitation reçue" : "les " + recues + " invitations reçues");
        }
        if (perdus.isEmpty()) {
            return null;
        }
        return new Confirmation("PERTES:" + e.getId() + ":" + voeux + ":" + invite + ":" + recues,
                AffectationService.nomComplet(e) + " perdra " + enumerer(perdus) + "."
                        + (invite.isEmpty() && recues == 0 ? "" : " Les étudiants concernés seront prévenus."));
    }

    private static String enumerer(List<String> mots) {
        int n = mots.size();
        return n == 1 ? mots.getFirst() : String.join(", ", mots.subList(0, n - 1)) + " et " + mots.getLast();
    }

    // ---------- L'encadrant ----------

    static boolean peutEncadrer(Utilisateur u) {
        return u.isActif() && ENCADRANTS.contains(u.getRole());
    }

    /**
     * L'encadrant actuel ; s'il est parti, tous ceux qui peuvent le remplacer. Un encadrant externe ne
     * remplace qu'un collègue de la même entreprise.
     */
    List<EncadrantPossible> encadrants(Projet p, AnneeUniversitaire active) {
        List<Utilisateur> possibles = peutEncadrer(p.getEncadrant()) ? List.of(p.getEncadrant())
                : utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(ENCADRANTS);
        return possibles(possibles, active).stream()
                .filter(e -> e.entreprise() == null || e.id().equals(p.getEncadrant().getId())
                        || e.entreprise().equals(p.getSujet().getEntreprise()))
                .toList();
    }

    /** Pour un projet commencé avant la plateforme : tous ceux qui encadrent, externes compris. */
    List<EncadrantPossible> tousLesEncadrants(AnneeUniversitaire active) {
        return possibles(utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(ENCADRANTS), active);
    }

    private List<EncadrantPossible> possibles(List<Utilisateur> possibles, AnneeUniversitaire active) {
        Set<Long> ids = possibles.stream().map(Utilisateur::getId).collect(Collectors.toSet());
        Map<Long, String> entreprises = externes.findAllById(ids).stream()
                .collect(Collectors.toMap(ProfilExterne::getId, ProfilExterne::getEntreprise));
        Map<Long, Integer> capacites = affectation.capacites(ids);
        Map<Long, Long> confies = affectation.encadrements(active);
        return possibles.stream()
                .map(u -> possible(u, entreprises.get(u.getId()), capacites.get(u.getId()),
                        confies.getOrDefault(u.getId(), 0L)))
                .toList();
    }

    private static EncadrantPossible possible(Utilisateur u, String entreprise, Integer capacite, long encadres) {
        Confirmation depassement = capacite == null || encadres < capacite ? null
                : new Confirmation("CAPACITE:" + u.getId() + ":" + encadres, AffectationService.nomComplet(u)
                        + " encadre déjà " + Journal.nombre(encadres, "projet") + " pour une capacité de " + capacite
                        + " : ce projet la dépasse.");
        return new EncadrantPossible(u.getId(), AffectationService.nomComplet(u), entreprise, capacite, encadres,
                depassement);
    }

    // ---------- Le planning de l'année active ----------

    /** Ce que la reprise change pour le planning de la filière ; null tant qu'il n'y en a pas. */
    String effetSurPlanning(Filiere filiere, AnneeUniversitaire active) {
        Planning planning = plannings.findByFiliereIdAndAnneeId(filiere.getId(), active.getId()).orElse(null);
        if (planning == null) {
            return null;
        }
        String code = filiere.getCode();
        int n = planning.getAjustements().size();
        String perte = n == 0 ? "" : " " + (n == 1 ? "L'ajustement fait" : "Les " + n + " ajustements faits")
                + " à la main " + (n == 1 ? "sera perdu." : "seront perdus.");
        if (!planning.estPublie()) {
            return "Le brouillon du planning de " + code + " ne contient pas ce projet : il ne pourra pas être publié "
                    + "avant d'être généré à nouveau." + perte;
        }
        if (planning.getSoutenances().stream().anyMatch(s -> s.estCommencee(horloge.instant()))) {
            return "Les soutenances de " + code + " ont commencé : ce projet ne pourra plus entrer dans le planning "
                    + "de cette année.";
        }
        return "Le planning de " + code + " est publié et ne contient pas ce projet : pour l'y ajouter, il faudra "
                + "retirer la publication, puis générer à nouveau le planning." + perte;
    }

    /** L'année d'un projet qui peut se reprendre commence avant l'année active. */
    static boolean passee(AnneeUniversitaire annee, AnneeUniversitaire active) {
        LocalDate debut = annee.getDateDebut();
        return !annee.getId().equals(active.getId()) && debut.isBefore(active.getDateDebut());
    }
}
