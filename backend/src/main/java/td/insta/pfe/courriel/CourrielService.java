package td.insta.pfe.courriel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envoi des e-mails de la plateforme. Un échec d'envoi est journalisé sans faire échouer
 * l'opération qui l'a déclenché : l'administrateur peut renvoyer une invitation.
 */
@Service
public class CourrielService {

    private static final Logger LOG = LoggerFactory.getLogger(CourrielService.class);

    private final JavaMailSender expediteur;
    private final String adresseExpediteur;

    public CourrielService(JavaMailSender expediteur,
            @Value("${app.courriel.expediteur:plateforme-pfe@insta.td}") String adresseExpediteur) {
        this.expediteur = expediteur;
        this.adresseExpediteur = adresseExpediteur;
    }

    public void envoyer(String destinataire, String sujet, String texte) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(adresseExpediteur);
        message.setTo(destinataire);
        message.setSubject(sujet);
        message.setText(texte);
        try {
            expediteur.send(message);
        } catch (MailException e) {
            LOG.error("Échec de l'envoi de l'e-mail « {} » : {}", sujet, e.getMessage());
        }
    }
}
