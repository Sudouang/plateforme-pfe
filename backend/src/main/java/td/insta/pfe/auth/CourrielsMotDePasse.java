package td.insta.pfe.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.MotDePasseService.CourrielJeton;
import td.insta.pfe.courriel.CourrielService;

/** Rédige et envoie les e-mails contenant un lien de mot de passe (US-09). */
@Component
public class CourrielsMotDePasse {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsMotDePasse(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = sansBarresFinales(urlPublique);
    }

    /** « http://pfe.insta.td/ » → « http://pfe.insta.td » (sans expression régulière). */
    public static String sansBarresFinales(String url) {
        int fin = url.length();
        while (fin > 0 && url.charAt(fin - 1) == '/') {
            fin--;
        }
        return url.substring(0, fin);
    }

    /**
     * L'e-mail part seulement si la transaction est validée (pas de lien vers un jeton annulé),
     * et en arrière-plan : la requête HTTP n'attend pas le serveur SMTP.
     */
    @Async
    @TransactionalEventListener
    public void envoyerApresValidation(CourrielJeton c) {
        String lien = urlPublique + "/mot-de-passe/nouveau?jeton=" + c.jeton();
        if (c.type() == JetonMotDePasse.Type.ACTIVATION) {
            courriels.envoyer(c.email(), "Activez votre compte – Plateforme PFE INSTA", """
                    Bonjour %s,

                    Un compte a été créé pour vous sur la plateforme de gestion des projets de fin
                    d'études de l'INSTA. Pour l'activer, choisissez votre mot de passe :

                    %s

                    Ce lien est valable 72 heures et ne fonctionne qu'une fois.
                    """.formatted(c.prenom(), lien));
        } else {
            courriels.envoyer(c.email(), "Réinitialisation de votre mot de passe – Plateforme PFE INSTA", """
                    Bonjour %s,

                    Vous avez demandé à réinitialiser votre mot de passe. Choisissez-en un nouveau :

                    %s

                    Ce lien est valable 1 heure et ne fonctionne qu'une fois. Si vous n'êtes pas
                    à l'origine de cette demande, ignorez cet e-mail : votre mot de passe actuel
                    reste valable.
                    """.formatted(c.prenom(), lien));
        }
    }
}
