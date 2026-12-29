package td.insta.pfe.evaluation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;

/**
 * Prévient l'étudiant que son résultat est publié (US-52) et l'envoie vers « Mes soutenances », où il lit
 * sa note (US-53). Le message ne donne jamais la note. L'e-mail part après la validation de la transaction : un échec d'envoi n'annule pas la publication.
 */
@Component
public class CourrielsResultats {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsResultats(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyer(ResultatPublie r) {
        courriels.envoyer(r.email(), "Résultat de votre soutenance publié – Plateforme PFE INSTA", """
                Bonjour %s,

                %s

                %s/soutenances/mes-soutenances

                Pour des raisons de confidentialité, cet e-mail ne contient pas votre note.
                """.formatted(r.prenom(), annonce(r), urlPublique));
    }

    /** Le même texte dans l'e-mail et la notification. */
    public static String annonce(ResultatPublie r) {
        return "Le résultat de la soutenance de votre projet « " + r.projet() + " » est publié. Consultez-le "
                + "dans la plateforme, page « Mes soutenances ».";
    }
}
