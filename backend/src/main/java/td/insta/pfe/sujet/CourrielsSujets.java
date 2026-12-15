package td.insta.pfe.sujet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.sujet.SujetService.SujetDecide;

/**
 * Prévient l'auteur d'un sujet de la décision du responsable de filière (US-16). Les
 * notifications dans l'application viendront avec US-32.
 */
@Component
public class CourrielsSujets {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsSujets(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    /** Après validation de la transaction seulement, et sans faire attendre le responsable. */
    @Async
    @TransactionalEventListener
    public void envoyerDecision(SujetDecide d) {
        String lien = urlPublique + "/sujets/" + d.sujetId();
        if (d.valide()) {
            courriels.envoyer(d.email(), "Sujet validé – Plateforme PFE INSTA", """
                    Bonjour %s,

                    Votre sujet « %s » a été validé par le responsable de filière. Il pourra être
                    proposé aux étudiants des filières visées.

                    %s
                    """.formatted(d.prenom(), d.titre(), lien));
        } else {
            courriels.envoyer(d.email(), "Sujet refusé – Plateforme PFE INSTA", """
                    Bonjour %s,

                    Votre sujet « %s » a été refusé par le responsable de filière, pour le motif
                    suivant :

                    %s

                    Vous pouvez le corriger puis le soumettre à nouveau :

                    %s
                    """.formatted(d.prenom(), d.titre(), d.motif(), lien));
        }
    }
}
