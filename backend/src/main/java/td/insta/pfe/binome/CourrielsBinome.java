package td.insta.pfe.binome;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
import td.insta.pfe.binome.RegleBinomeService.InvitationAnnulee;
import td.insta.pfe.courriel.CourrielService;

/**
 * Prévient un étudiant qu'un camarade l'invite à former un binôme, ou que son invitation a été
 * annulée parce que sa filière interdit les binômes cette année (US-20).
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
        courriels.envoyer(i.email(), "Invitation à former un binôme – Plateforme PFE INSTA", """
                Bonjour %s,

                %s vous invite à former un binôme pour votre projet de fin d'études.
                Retrouvez cette invitation sur votre page « Mon binôme » :

                %s/binome
                """.formatted(i.prenomInvite(), i.auteur(), urlPublique));
    }

    @Async
    @TransactionalEventListener
    public void envoyerAnnulation(InvitationAnnulee a) {
        courriels.envoyer(a.email(), "Invitation annulée – Plateforme PFE INSTA", """
                Bonjour %s,

                Votre invitation à %s a été annulée : les binômes ne sont plus autorisés
                en filière %s pour l'année %s. Chaque étudiant réalise son PFE seul.

                %s/binome
                """.formatted(a.prenomAuteur(), a.invite(), a.filiere(), a.annee(), urlPublique));
    }
}
