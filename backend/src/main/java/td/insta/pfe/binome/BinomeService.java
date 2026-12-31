package td.insta.pfe.binome;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
import td.insta.pfe.binome.BinomeDtos.Refus;
import td.insta.pfe.binome.EvenementsGroupe.BinomeForme;
import td.insta.pfe.binome.EvenementsGroupe.GroupeVaDisparaitre;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Formation des binômes (BF-06). Un étudiant invite un camarade de sa filière (US-20) ; il n'a
 * qu'une invitation en attente à la fois et peut l'annuler. Le responsable de la filière peut
 * interdire les binômes pour l'année (voir RegleBinomeService). Son groupe naît à la première
 * invitation. L'invité est prévenu par e-mail et voit l'invitation sur sa page « Mon binôme ».
 * Il l'accepte ou la refuse, avec un motif facultatif (US-21) ; l'auteur est prévenu de la réponse.
 * Un étudiant n'appartient qu'à un seul groupe : à l'acceptation, les autres invitations en
 * attente des deux étudiants deviennent caduques et les camarades concernés en sont prévenus.
 * Après la date limite des vœux de la filière (US-22), les groupes sont figés.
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
    private final VerrouFormation verrou;
    private final ProjetRepository projets;
    private final AnciensEtudiants anciens;

    public BinomeService(GroupeRepository groupes, InvitationRepository invitations, ProfilEtudiantRepository profils,
            AnneeUniversitaireRepository annees, ApplicationEventPublisher evenements,
            BinomeInterditRepository interdits, VerrouFormation verrou, ProjetRepository projets,
            AnciensEtudiants anciens) {
        this.groupes = groupes;
        this.invitations = invitations;
        this.profils = profils;
        this.annees = annees;
        this.evenements = evenements;
        this.interdits = interdits;
        this.verrou = verrou;
        this.projets = projets;
        this.anciens = anciens;
    }

    /** Invitation enregistrée : l'e-mail à l'invité part après la validation de la transaction. */
    public record InvitationEnvoyee(String email, String prenomInvite, String auteur) {
    }

    /** Réponse de l'invité, envoyée à l'auteur ; motif null pour une acceptation ou un refus sans motif. */
    public record ReponseInvitation(String email, String prenomAuteur, String invite, boolean acceptee,
            String motif) {
    }

    /** Invitation devenue caduque parce que l'un des deux étudiants a formé un binôme avec un autre. */
    public record InvitationCaduque(String email, String prenom, String explication) {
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
        boolean complet = groupe != null && groupe.estComplet();
        Refus refus = groupe == null || complet || envoyee != null ? null
                : invitations.findFirstByGroupeIdAndStatutOrderByDateReponseDescIdDesc(groupe.getId(),
                        StatutInvitation.REFUSEE)
                        .map(i -> new Refus(Etudiant.de(i.getInvite()), i.getDateReponse(), i.getMotifRefus()))
                        .orElse(null);
        List<InvitationVue> recues = invitations.recues(etudiantId, annee.getId()).stream()
                .map(i -> new InvitationVue(i.getId(), Etudiant.de(fondateur(i.getGroupe())), i.getDateEnvoi()))
                .toList();
        String reprisDe = groupe == null ? null
                : projets.findByGroupeId(groupe.getId()).map(Projet::getAnneeOrigine).orElse(null);
        return new MonBinome(annee.getLibelle(), profil.getFiliere().getCode(), autorises(profil, annee), membres,
                complet, envoyee, refus, recues, reprisDe, anciens.retireDepuis(profil, annee).orElse(null));
    }

    /**
     * Camarades que l'étudiant peut inviter : comptes étudiants actifs de sa filière, sans binôme
     * complet cette année, filtrés par nom, prénom ou matricule (sans tenir compte des accents).
     */
    @Transactional(readOnly = true)
    public List<Etudiant> camarades(Long etudiantId, String texte) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profil(etudiantId);
        Set<Long> pris = new HashSet<>(groupes.etudiantsEnBinomeComplet(annee.getId()));
        projets.etudiantsRepris(annee.getId()).forEach(r -> pris.add((Long) r[1]));
        pris.addAll(anciens.retires(profil.getFiliere().getId(), annee));
        if (!autorises(profil, annee) || pris.contains(etudiantId)) {
            return List.of();
        }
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
        verifierOuverture(auteur, annee);
        exigerInscrit(auteur, annee);
        if (etudiantId.equals(inviteId)) {
            throw invalide("Vous ne pouvez pas vous inviter vous-même.");
        }
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId()).orElse(null);
        if (groupe != null) {
            if (groupe.estComplet()) {
                throw conflit("Vous avez déjà un binôme.");
            }
            if (reprend(groupe)) {
                throw conflit("Vous reprenez votre projet d'une année précédente : vous ne pouvez plus former de "
                        + "binôme cette année.");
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
        anciens.retireDepuis(invite, annee).ifPresent(a -> {
            throw conflit(nomComplet(invite.getUtilisateur()) + " a déjà soutenu son projet, en " + a + ".");
        });
        groupes.deLEtudiant(inviteId, annee.getId()).ifPresent(g -> {
            if (g.estComplet()) {
                throw conflit(nomComplet(invite.getUtilisateur()) + " a déjà un binôme.");
            }
            if (reprend(g)) {
                throw conflit(dejaUnProjet(invite.getUtilisateur()));
            }
        });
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

    /**
     * L'étudiant rejoint le groupe qui l'invite. S'il avait son propre groupe (seul, après avoir
     * invité quelqu'un), ce groupe disparaît. Ses autres invitations en attente, et celles reçues
     * par son nouveau binôme, deviennent caduques.
     */
    public MonBinome accepter(Long etudiantId, Long invitationId) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profil(etudiantId);
        Invitation invitation = recue(etudiantId, invitationId, annee);
        if (!autorises(profil, annee)) {
            throw conflit("Les binômes ne sont pas autorisés en filière " + profil.getFiliere().getCode()
                    + " pour l'année " + annee.getLibelle() + " : chaque étudiant réalise son PFE seul.");
        }
        verifierOuverture(profil, annee);
        exigerInscrit(profil, annee);
        Groupe rejoint = invitation.getGroupe();
        Utilisateur auteur = fondateur(rejoint);
        Utilisateur moi = profil.getUtilisateur();
        Groupe ancien = groupes.deLEtudiant(etudiantId, annee.getId()).orElse(null);
        if (ancien != null) {
            if (ancien.estComplet()) {
                throw conflit("Vous avez déjà un binôme.");
            }
            if (reprend(ancien)) {
                throw conflit("Vous reprenez votre projet d'une année précédente : vous ne pouvez plus former de "
                        + "binôme cette année.");
            }
            // Invitations croisées : celle adressée à l'auteur disparaît sans e-mail, il forme le binôme.
            invitations.findByGroupeIdAndStatut(ancien.getId(), StatutInvitation.EN_ATTENTE)
                    .filter(i -> !i.getInvite().getId().equals(auteur.getId()))
                    .ifPresent(i -> caduque(i.getInvite(), "L'invitation de " + nomComplet(moi)
                            + " n'est plus valable : " + nomComplet(moi) + " a formé un binôme avec "
                            + nomComplet(auteur) + "."));
            // Le groupe seul disparaît, avec ses invitations, avant que l'étudiant en rejoigne un autre.
            supprimer(ancien);
        }
        if (rejoint.estComplet()) {
            throw conflit(nomComplet(auteur) + " a déjà un binôme.");
        }
        if (reprend(rejoint)) {
            throw conflit(dejaUnProjet(auteur));
        }
        rejoint.accueillir(moi);
        invitation.accepter();
        evenements.publishEvent(new BinomeForme(rejoint.getId()));
        annulerRecues(moi, auteur, invitation, annee);
        annulerRecues(auteur, moi, invitation, annee);
        evenements.publishEvent(new ReponseInvitation(auteur.getEmail(), auteur.getPrenom(), nomComplet(moi), true,
                null));
        groupes.flush();
        return etat(etudiantId);
    }

    /** L'étudiant décline l'invitation ; l'auteur reçoit le motif s'il y en a un. */
    public MonBinome refuser(Long etudiantId, Long invitationId, String motif) {
        AnneeUniversitaire annee = anneeActive();
        profil(etudiantId);
        Invitation invitation = recue(etudiantId, invitationId, annee);
        invitation.refuser(motif);
        Utilisateur auteur = fondateur(invitation.getGroupe());
        evenements.publishEvent(new ReponseInvitation(auteur.getEmail(), auteur.getPrenom(),
                nomComplet(invitation.getInvite()), false, invitation.getMotifRefus()));
        return etat(etudiantId);
    }

    /** Invitations en attente reçues par l'étudiant qui vient de former un binôme avec son camarade. */
    private void annulerRecues(Utilisateur etudiant, Utilisateur camarade, Invitation acceptee,
            AnneeUniversitaire annee) {
        for (Invitation i : invitations.recues(etudiant.getId(), annee.getId())) {
            if (!i.getId().equals(acceptee.getId())) {
                i.annuler();
                caduque(fondateur(i.getGroupe()), "Votre invitation à " + nomComplet(etudiant)
                        + " a été annulée : " + nomComplet(etudiant) + " a formé un binôme avec "
                        + nomComplet(camarade) + ".");
            }
        }
    }

    /**
     * US-80 : ces étudiants reprennent un projet. Le groupe que chacun a ouvert seul, ou le binôme
     * qu'ils ont formé ensemble, disparaît avec ses vœux ; leurs invitations, envoyées et reçues, sont annulées et les autres étudiants prévenus.
     */
    public void quitterPourReprise(List<Utilisateur> etudiants, AnneeUniversitaire annee) {
        Set<Long> repris = etudiants.stream().map(Utilisateur::getId).collect(Collectors.toSet());
        for (Utilisateur e : etudiants) {
            for (Invitation i : invitations.recues(e.getId(), annee.getId())) {
                Utilisateur auteur = fondateur(i.getGroupe());
                i.annuler();
                if (!repris.contains(auteur.getId())) {
                    caduque(auteur, "Votre invitation à " + nomComplet(e) + " a été annulée : " + dejaUnProjet(e));
                }
            }
        }
        invitations.flush();
        for (Utilisateur e : etudiants) {
            groupes.deLEtudiant(e.getId(), annee.getId()).ifPresent(g -> {
                invitations.findByGroupeIdAndStatut(g.getId(), StatutInvitation.EN_ATTENTE)
                        .ifPresent(i -> caduque(i.getInvite(), "L'invitation de " + nomComplet(e)
                                + " n'est plus valable : " + dejaUnProjet(e)));
                supprimer(g);
            });
        }
    }

    /** Supprime un groupe de l'année avec ses vœux et ses invitations ; l'appelant a vérifié qu'il le peut. */
    public void supprimer(Groupe groupe) {
        evenements.publishEvent(new GroupeVaDisparaitre(groupe.getId()));
        invitations.deleteAll(invitations.findByGroupeId(groupe.getId()));
        groupes.delete(groupe);
        groupes.flush();
    }

    /** Le groupe reprend un projet d'une année passée (US-80) : sa composition ne change plus. */
    private boolean reprend(Groupe groupe) {
        return projets.existsByGroupeIdAndReprisLeIsNotNull(groupe.getId());
    }

    private static String dejaUnProjet(Utilisateur u) {
        return nomComplet(u) + " a déjà un projet cette année.";
    }

    private void caduque(Utilisateur destinataire, String explication) {
        evenements.publishEvent(new InvitationCaduque(destinataire.getEmail(), destinataire.getPrenom(), explication));
    }

    /** Invitation en attente adressée à cet étudiant pour l'année active. */
    private Invitation recue(Long etudiantId, Long invitationId, AnneeUniversitaire annee) {
        return invitations.findById(invitationId)
                .filter(i -> i.getInvite().getId().equals(etudiantId)
                        && i.getStatut() == StatutInvitation.EN_ATTENTE
                        && i.getGroupe().getAnnee().getId().equals(annee.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Cette invitation n'existe pas ou n'attend plus de réponse."));
    }

    /** Après la date limite des vœux de la filière, les groupes sont figés. */
    private void verifierOuverture(ProfilEtudiant profil, AnneeUniversitaire annee) {
        verrou.raison(profil.getFiliere().getId(), annee.getId()).ifPresent(r -> {
            throw conflit(r);
        });
    }

    /** US-80 : inviter ou accepter crée un groupe ; un étudiant qui a soutenu se réinscrirait donc lui-même. */
    private void exigerInscrit(ProfilEtudiant profil, AnneeUniversitaire annee) {
        anciens.retireDepuis(profil, annee).ifPresent(a -> {
            throw conflit(AnciensEtudiants.explication(a));
        });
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
