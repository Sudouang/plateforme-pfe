package td.insta.pfe.binome;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.binome.BinomeService.InvitationCaduque;
import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
import td.insta.pfe.binome.BinomeService.ReponseInvitation;
import td.insta.pfe.binome.RegleBinomeService.InvitationAnnulee;
import td.insta.pfe.courriel.CourrielService;

/**
 * E-mails des binômes : invitation reçue, invitation annulée parce que la filière interdit les
 * binômes cette année (US-20), réponse de l'invité et invitation devenue caduque (US-21).
 */
@Component
public class CourrielsBinome {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsBinome(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    /** Après validation de la transaction seulement, et sans faire attendre l'auteur de l'invitation. */
    @Async
    @TransactionalEventListener
    public void envoyerInvitation(InvitationEnvoyee i) {
        courriels.envoyerSecondaire(i.email(), "Invitation à former un binôme – Plateforme PFE INSTA", """
                Bonjour %s,

                %s vous invite à former un binôme pour votre projet de fin d'études.
                Retrouvez cette invitation sur votre page « Mon binôme » :

                %s/binome
                """.formatted(i.prenomInvite(), i.auteur(), urlPublique));
    }

    @Async
    @TransactionalEventListener
    public void envoyerAnnulation(InvitationAnnulee a) {
        courriels.envoyerSecondaire(a.email(), "Invitation annulée – Plateforme PFE INSTA", """
                Bonjour %s,

                Votre invitation à %s a été annulée : les binômes ne sont plus autorisés
                en filière %s pour l'année %s. Chaque étudiant réalise son PFE seul.

                %s/binome
                """.formatted(a.prenomAuteur(), a.invite(), a.filiere(), a.annee(), urlPublique));
    }

    @Async
    @TransactionalEventListener
    public void envoyerReponse(ReponseInvitation r) {
        String corps;
        if (r.acceptee()) {
            corps = "%s a accepté votre invitation : vous formez désormais un binôme.".formatted(r.invite());
        } else if (r.motif() == null) {
            corps = "%s a décliné votre invitation à former un binôme.".formatted(r.invite());
        } else {
            corps = "%s a décliné votre invitation à former un binôme, avec ce message :%n%n« %s »"
                    .formatted(r.invite(), r.motif());
        }
        courriels.envoyerSecondaire(r.email(), (r.acceptee() ? "Invitation acceptée" : "Invitation déclinée")
                + " – Plateforme PFE INSTA", """
                Bonjour %s,

                %s

                %s/binome
                """.formatted(r.prenomAuteur(), corps, urlPublique));
    }

    @Async
    @TransactionalEventListener
    public void envoyerCaducite(InvitationCaduque c) {
        courriels.envoyerSecondaire(c.email(), "Invitation retirée – Plateforme PFE INSTA", """
                Bonjour %s,

                %s

                %s/binome
                """.formatted(c.prenom(), c.explication(), urlPublique));
    }
}
