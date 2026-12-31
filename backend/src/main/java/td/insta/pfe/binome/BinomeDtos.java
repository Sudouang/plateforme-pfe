package td.insta.pfe.binome;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.utilisateur.Utilisateur;

/** Échanges de l'API des binômes (US-20, US-21). */
public final class BinomeDtos {

    private BinomeDtos() {
    }

    public record DemandeInvitation(@NotNull Long etudiantId) {
    }

    public record DemandeRegle(@NotNull Boolean binomesAutorises) {
    }

    /** Refus d'une invitation : le motif est facultatif. */
    public record DemandeRefus(@Size(max = Invitation.MOTIF_MAX) String motif) {
    }

    /**
     * Règle d'une filière pour l'année active, vue par son responsable ou l'administrateur :
     * binômes permis ou non, qui l'a décidé, et ce qui existe déjà.
     */
    public record RegleFiliere(Long filiereId, String code, String nom, boolean binomesAutorises,
            String decideur, Instant dateDecision, long binomesFormes, long invitationsEnAttente) {
    }

    public record Regles(String annee, List<RegleFiliere> filieres) {
    }

    /** Un étudiant, tel que ses camarades le voient. */
    public record Etudiant(Long id, String prenom, String nom, String matricule) {

        static Etudiant de(ProfilEtudiant p) {
            Utilisateur u = p.getUtilisateur();
            return new Etudiant(u.getId(), u.getPrenom(), u.getNom(), p.getMatricule());
        }

        static Etudiant de(Utilisateur u) {
            return new Etudiant(u.getId(), u.getPrenom(), u.getNom(), null);
        }
    }

    /** Invitation vue par son auteur (avec l'invité) ou par l'invité (avec l'auteur). */
    public record InvitationVue(Long id, Etudiant etudiant, Instant dateEnvoi) {
    }

    /** Dernier refus reçu par l'auteur d'une invitation, avec le motif éventuel. */
    public record Refus(Etudiant etudiant, Instant date, String motif) {
    }

    /**
     * État de l'étudiant connecté : sa filière permet-elle les binômes cette année, membres de son
     * groupe (lui compris), invitation qu'il attend en retour, dernier refus reçu tant qu'il est
     * seul, et invitations qu'il a reçues. {@code reprisDe} : année du projet qu'il reprend, sinon null (US-80).
     * {@code dejaSoutenu} : année où il a soutenu, s'il n'est pas réinscrit cette année, sinon null.
     */
    public record MonBinome(String annee, String filiere, boolean binomesAutorises, List<Etudiant> membres,
            boolean complet, InvitationVue invitationEnvoyee, Refus dernierRefus,
            List<InvitationVue> invitationsRecues, String reprisDe, String dejaSoutenu) {
    }
}
