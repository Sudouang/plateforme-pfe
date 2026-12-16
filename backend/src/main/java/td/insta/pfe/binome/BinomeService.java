package td.insta.pfe.binome;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeDtos.Etudiant;
import td.insta.pfe.binome.BinomeDtos.InvitationVue;
import td.insta.pfe.binome.BinomeDtos.MonBinome;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Formation des binômes (BF-06). Un étudiant invite un camarade de sa filière (US-20) ; il n'a
 * qu'une invitation en attente à la fois et peut l'annuler. Le responsable de la filière peut
 * interdire les binômes pour l'année (voir RegleBinomeService). Son groupe naît à la première
 * invitation. L'invité est prévenu par e-mail et voit l'invitation sur sa page « Mon binôme » ;
 * il l'accepte ou la refuse avec US-21.
 */
@Service
@Transactional
public class BinomeService {

    private final GroupeRepository groupes;
    private final InvitationRepository invitations;
    private final ProfilEtudiantRepository profils;
    private final AnneeUniversitaireRepository annees;
    private final ApplicationEventPublisher evenements;
    private final BinomeInterditRepository interdits;

    public BinomeService(GroupeRepository groupes, InvitationRepository invitations, ProfilEtudiantRepository profils,
            AnneeUniversitaireRepository annees, ApplicationEventPublisher evenements,
            BinomeInterditRepository interdits) {
        this.groupes = groupes;
        this.invitations = invitations;
        this.profils = profils;
        this.annees = annees;
        this.evenements = evenements;
        this.interdits = interdits;
    }

    /** Invitation enregistrée : l'e-mail à l'invité part après la validation de la transaction. */
    public record InvitationEnvoyee(String email, String prenomInvite, String auteur) {
    }

    @Transactional(readOnly = true)
    public MonBinome etat(Long etudiantId) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profil(etudiantId);
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId()).orElse(null);
        List<Etudiant> membres = groupe == null ? List.of(Etudiant.de(profil))
                : groupe.getMembres().stream().map(m -> Etudiant.de(m.getEtudiant())).toList();
        InvitationVue envoyee = groupe == null ? null
                : invitations.findByGroupeIdAndStatut(groupe.getId(), StatutInvitation.EN_ATTENTE)
                        .map(i -> new InvitationVue(i.getId(), Etudiant.de(i.getInvite()), i.getDateEnvoi()))
                        .orElse(null);
        List<InvitationVue> recues = invitations.recues(etudiantId, annee.getId()).stream()
                .map(i -> new InvitationVue(i.getId(), Etudiant.de(fondateur(i.getGroupe())), i.getDateEnvoi()))
                .toList();
        return new MonBinome(annee.getLibelle(), profil.getFiliere().getCode(), autorises(profil, annee), membres,
                groupe != null && groupe.estComplet(), envoyee, recues);
    }

    /**
     * Camarades que l'étudiant peut inviter : comptes étudiants actifs de sa filière, sans binôme
     * complet cette année, filtrés par nom, prénom ou matricule (sans tenir compte des accents).
     */
    @Transactional(readOnly = true)
    public List<Etudiant> camarades(Long etudiantId, String texte) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profil(etudiantId);
        if (!autorises(profil, annee)) {
            return List.of();
        }
        Set<Long> pris = new HashSet<>(groupes.etudiantsEnBinomeComplet(annee.getId()));
        String recherche = Textes.normaliser(texte);
        return profils.findByFiliereId(profil.getFiliere().getId()).stream()
                .filter(p -> !p.getId().equals(etudiantId) && invitable(p.getUtilisateur()) && !pris.contains(p.getId()))
                .filter(p -> recherche.isEmpty() || Textes.normaliser(
                        p.getUtilisateur().getPrenom() + " " + p.getUtilisateur().getNom() + " " + p.getMatricule())
                        .contains(recherche))
                .map(Etudiant::de)
                .sorted((a, b) -> Textes.normaliser(a.nom() + " " + a.prenom())
                        .compareTo(Textes.normaliser(b.nom() + " " + b.prenom())))
                .toList();
    }

    public MonBinome inviter(Long etudiantId, Long inviteId) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant auteur = profil(etudiantId);
        if (!autorises(auteur, annee)) {
            throw conflit("Les binômes ne sont pas autorisés en filière " + auteur.getFiliere().getCode()
                    + " pour l'année " + annee.getLibelle() + " : chaque étudiant réalise son PFE seul.");
        }
        if (etudiantId.equals(inviteId)) {
            throw invalide("Vous ne pouvez pas vous inviter vous-même.");
        }
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId()).orElse(null);
        if (groupe != null) {
            if (groupe.estComplet()) {
                throw conflit("Vous avez déjà un binôme.");
            }
            invitations.findByGroupeIdAndStatut(groupe.getId(), StatutInvitation.EN_ATTENTE).ifPresent(i -> {
                throw conflit("Vous avez déjà invité " + nomComplet(i.getInvite())
                        + " : annulez cette invitation avant d'en envoyer une autre.");
            });
        }
        ProfilEtudiant invite = profils.findById(inviteId)
                .filter(p -> invitable(p.getUtilisateur()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Étudiant introuvable."));
        if (!invite.getFiliere().getId().equals(auteur.getFiliere().getId())) {
            throw conflit("Vous ne pouvez inviter qu'un étudiant de votre filière (" + auteur.getFiliere().getCode()
                    + ").");
        }
        if (groupes.deLEtudiant(inviteId, annee.getId()).filter(Groupe::estComplet).isPresent()) {
            throw conflit(nomComplet(invite.getUtilisateur()) + " a déjà un binôme.");
        }
        if (groupe == null) {
            groupe = groupes.save(new Groupe(annee, auteur.getFiliere(), auteur.getUtilisateur()));
        }
        invitations.save(new Invitation(groupe, invite.getUtilisateur()));
        Utilisateur i = invite.getUtilisateur();
        evenements.publishEvent(new InvitationEnvoyee(i.getEmail(), i.getPrenom(), nomComplet(auteur.getUtilisateur())));
        return etat(etudiantId);
    }

    /** Retire l'invitation en attente ; le groupe reste, avec son seul fondateur. */
    public MonBinome annuler(Long etudiantId) {
        AnneeUniversitaire annee = anneeActive();
        groupes.deLEtudiant(etudiantId, annee.getId())
                .flatMap(g -> invitations.findByGroupeIdAndStatut(g.getId(), StatutInvitation.EN_ATTENTE))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Vous n'avez aucune invitation en attente."))
                .annuler();
        return etat(etudiantId);
    }

    /** Sans décision contraire du responsable de la filière, les binômes sont permis. */
    private boolean autorises(ProfilEtudiant profil, AnneeUniversitaire annee) {
        return !interdits.existsByFiliereIdAndAnneeId(profil.getFiliere().getId(), annee.getId());
    }

    private static boolean invitable(Utilisateur u) {
        return u.isActif() && u.getRole() == Role.ETUDIANT;
    }

    private static Utilisateur fondateur(Groupe g) {
        return g.getMembres().getFirst().getEtudiant();
    }

    private static String nomComplet(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit(
                "Aucune année universitaire n'est active : les binômes ne peuvent pas encore être formés."));
    }

    private ProfilEtudiant profil(Long etudiantId) {
        return profils.findById(etudiantId).orElseThrow(() -> conflit(
                "Votre compte n'est rattaché à aucune filière : contactez l'administrateur."));
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
