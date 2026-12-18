package td.insta.pfe.rappel;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.courriel.CourrielService;

/** E-mail de rappel d'échéance (US-33) : un avis important, envoyé quelle que soit la préférence. */
@Component
public class CourrielsRappels {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsRappels(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyer(EcheanceProche e) {
        String date = Formats.date(e.dateLimite());
        courriels.envoyer(e.email(), "Échéance le " + date + " : " + e.jalon() + " – Plateforme PFE INSTA", """
                Bonjour %s,

                La date limite du jalon « %s » est le %s, %s.
                Votre projet « %s » n'a encore déposé aucun livrable pour ce jalon.

                Déposez-le depuis la page Jalons :

                %s/jalons
                """.formatted(e.prenom(), e.jalon(), date, dans(e.jours()), e.projet(), urlPublique));
    }

    public static String dans(long jours) {
        return jours <= 1 ? "demain" : "dans " + jours + " jours";
    }
}
