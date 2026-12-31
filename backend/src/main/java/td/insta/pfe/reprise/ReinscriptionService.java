package td.insta.pfe.reprise;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.affectation.AffectationRepository;
import td.insta.pfe.affectation.AffectationService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.BinomeService;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.InvitationRepository;
import td.insta.pfe.binome.StatutInvitation;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.AnciensEtudiants.Ancien;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reprise.EvenementsReprise.AvisReinscription;
import td.insta.pfe.reprise.RepriseDtos.DejaSoutenu;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.ListeVoeuxRepository;

/**
 * Réinscrire cette année un étudiant qui a déjà soutenu, par exemple parce qu'il a échoué (US-80). Cela crée
 * son groupe, seul, dans l'année active : il revient dans toutes les listes et prend un nouveau sujet. C'est
 * le responsable qui décide : la plateforme ne connaît aucun seuil de réussite et ne regarde pas la note.
 */
@Service
@Transactional
public class ReinscriptionService {

    private final AnneeReprise annee;
    private final AnciensEtudiants anciens;
    private final ProfilEtudiantRepository profils;
    private final GroupeRepository groupes;
    private final ProjetRepository projets;
    private final AffectationRepository affectations;
    private final ListeVoeuxRepository listes;
    private final InvitationRepository invitations;
    private final BinomeService binomes;
    private final ApplicationEventPublisher evenements;
    private final Journal journal;

    ReinscriptionService(AnneeReprise annee, AnciensEtudiants anciens, ProfilEtudiantRepository profils,
            GroupeRepository groupes, ProjetRepository projets, AffectationRepository affectations,
            ListeVoeuxRepository listes, InvitationRepository invitations, BinomeService binomes,
            ApplicationEventPublisher evenements, Journal journal) {
        this.annee = annee;
        this.anciens = anciens;
        this.profils = profils;
        this.groupes = groupes;
        this.projets = projets;
        this.affectations = affectations;
        this.listes = listes;
        this.invitations = invitations;
        this.binomes = binomes;
        this.evenements = evenements;
        this.journal = journal;
    }

    /** Les étudiants de ces filières qui ont soutenu une année passée, par ordre alphabétique. */
    @Transactional(readOnly = true)
    public List<DejaSoutenu> dejaSoutenus(Collection<Long> filieres, AnneeUniversitaire active) {
        List<Ancien> soutenus = anciens.de(filieres, active).stream().filter(Ancien::soutenu).toList();
        if (soutenus.isEmpty()) {
            return List.of();
        }
        Map<Long, ProfilEtudiant> parId = profils.findByIdIn(soutenus.stream().map(Ancien::etudiantId).toList())
                .stream().collect(Collectors.toMap(ProfilEtudiant::getId, Function.identity()));
        return soutenus.stream().map(a -> {
            ProfilEtudiant p = parId.get(a.etudiantId());
            return new DejaSoutenu(a.etudiantId(), AffectationService.nomComplet(p.getUtilisateur()),
                    p.getMatricule(), p.getFiliere().getCode(), a.annee(), a.titre(), a.enGroupe(),
                    a.enGroupe() ? nonAnnulable(a.etudiantId(), active) : null,
                    p.getUtilisateur().isActif() ? null : "Compte désactivé.");
        }).sorted(Comparator.comparing((DejaSoutenu d) -> Textes.normaliser(d.nom()))
                .thenComparing(DejaSoutenu::matricule)).toList();
    }

    public void reinscrire(Long utilisateurId, Long etudiantId) {
        AnneeUniversitaire active = annee.verrouiller();
        ProfilEtudiant profil = profil(utilisateurId, etudiantId);
        Utilisateur e = profil.getUtilisateur();
        String nom = AffectationService.nomComplet(e);
        if (!e.isActif()) {
            throw AnneeReprise.conflit("Le compte de " + nom + " est désactivé : demandez à l'administrateur de le "
                    + "réactiver.");
        }
        if (anciens.retireDepuis(profil, active).isEmpty()) {
            throw AnneeReprise.conflit(nom + " est déjà dans les listes de cette année.");
        }
        Groupe groupe = groupes.saveAndFlush(new Groupe(active, profil.getFiliere(), e));
        prevenir(groupe, e, false);
        journal.noter(ActionJournal.ETUDIANT_REINSCRIT, utilisateurId, active, groupe.getFiliere().getCode(), nom, null);
    }

    /** Annule une réinscription faite par erreur, tant que l'étudiant n'a rien fait de son année. */
    public void annuler(Long utilisateurId, Long etudiantId) {
        AnneeUniversitaire active = annee.verrouiller();
        ProfilEtudiant profil = profil(utilisateurId, etudiantId);
        boolean reinscrit = anciens.de(List.of(profil.getFiliere().getId()), active).stream()
                .anyMatch(a -> a.etudiantId().equals(etudiantId) && a.soutenu() && a.enGroupe());
        if (!reinscrit) {
            throw AnneeReprise.introuvable("Réinscription introuvable.");
        }
        String raison = nonAnnulable(etudiantId, active);
        if (raison != null) {
            throw AnneeReprise.conflit(raison);
        }
        Utilisateur e = profil.getUtilisateur();
        Groupe groupe = groupes.deLEtudiant(etudiantId, active.getId()).orElseThrow();
        prevenir(groupe, e, true);
        binomes.supprimer(groupe);
        journal.noter(ActionJournal.REINSCRIPTION_ANNULEE, utilisateurId, active, profil.getFiliere().getCode(),
                AffectationService.nomComplet(e), null);
    }

    private String nonAnnulable(Long etudiantId, AnneeUniversitaire active) {
        Groupe g = groupes.deLEtudiant(etudiantId, active.getId()).orElseThrow();
        if (projets.findByGroupeId(g.getId()).isPresent()) {
            return "Un sujet lui est déjà affecté : la réinscription ne s'annule plus.";
        }
        if (affectations.existsByGroupeId(g.getId())) {
            return "Son groupe figure dans le résultat de l'affectation : la réinscription ne s'annule plus.";
        }
        if (g.estComplet()) {
            return "Un binôme est déjà formé : la réinscription ne s'annule plus.";
        }
        if (listes.findByGroupeId(g.getId()).isPresent()) {
            return "Des vœux sont déjà classés : la réinscription ne s'annule plus.";
        }
        if (invitations.findByGroupeIdAndStatut(g.getId(), StatutInvitation.EN_ATTENTE).isPresent()
                || !invitations.recues(etudiantId, active.getId()).isEmpty()) {
            return "Une invitation attend une réponse : la réinscription ne s'annule pas pour l'instant.";
        }
        return null;
    }

    private void prevenir(Groupe groupe, Utilisateur e, boolean annulee) {
        evenements.publishEvent(new AvisReinscription(e.getEmail(), e.getPrenom(), annulee,
                groupe.getFiliere().getCode(), groupe.getAnnee().getLibelle()));
    }

    /** Un étudiant d'une filière de l'utilisateur ; introuvable sinon, pour ne rien révéler des autres. */
    private ProfilEtudiant profil(Long utilisateurId, Long etudiantId) {
        var siennes = annee.filieres(utilisateurId);
        return profils.findById(etudiantId).filter(p -> siennes.contains(p.getFiliere().getId()))
                .orElseThrow(() -> AnneeReprise.introuvable("Étudiant introuvable."));
    }
}
