package td.insta.pfe.voeu;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.voeu.VoeuxService.VoeuxModifies;

/** Prévient un membre d'un binôme que l'autre a modifié leurs vœux communs (US-22). */
@Component
public class CourrielsVoeux {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsVoeux(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyerModification(VoeuxModifies m) {
        String liste = IntStream.range(0, m.titres().size())
                .mapToObj(i -> (i + 1) + ". " + m.titres().get(i)).collect(Collectors.joining("\n"));
        courriels.envoyerSecondaire(m.email(), "Vœux modifiés par votre binôme – Plateforme PFE INSTA", """
                Bonjour %s,

                %s a modifié vos vœux. Voici votre classement :

                %s

                %s/voeux
                """.formatted(m.prenom(), m.auteur(), liste, urlPublique));
    }
}
