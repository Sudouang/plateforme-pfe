package td.insta.pfe.evaluation;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;

/**
 * Prévient l'étudiant que son résultat est publié (US-52), sans jamais donner la note. L'e-mail part
 * après la validation de la transaction : un échec d'envoi n'annule pas la publication.
 */
@Component
public class CourrielsResultats {

    private final CourrielService courriels;

    public CourrielsResultats(CourrielService courriels) {
        this.courriels = courriels;
    }

    @Async
    @TransactionalEventListener
    public void envoyer(ResultatPublie r) {
        courriels.envoyer(r.email(), "Résultat de votre soutenance publié – Plateforme PFE INSTA", """
                Bonjour %s,

                %s

                Pour des raisons de confidentialité, cet e-mail ne contient pas votre note.
                """.formatted(r.prenom(), annonce(r)));
    }

    /** Le même texte dans l'e-mail et la notification ; à adapter quand l'étudiant lira sa note ici (US-53). */
    public static String annonce(ResultatPublie r) {
        return "Le résultat de la soutenance de votre projet « " + r.projet() + " » est publié. Pour connaître "
                + "votre note, adressez-vous au responsable de la filière " + r.filiere() + ".";
    }
}
