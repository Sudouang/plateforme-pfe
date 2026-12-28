package td.insta.pfe.courriel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Envoi des e-mails de la plateforme. Un échec d'envoi est journalisé sans faire échouer
 * l'opération qui l'a déclenché : l'administrateur peut renvoyer une invitation.
 * <p>
 * US-33 : {@link #envoyer} sert aux e-mails importants (validation, commentaire, rappel
 * d'échéance, liens de mot de passe), qui partent toujours ; {@link #envoyerSecondaire} aux autres
 * avis, que l'utilisateur peut choisir de ne recevoir que dans l'application.
 */
@Service
public class CourrielService {

    private static final Logger LOG = LoggerFactory.getLogger(CourrielService.class);

    private final JavaMailSender expediteur;
    private final String adresseExpediteur;

    private final UtilisateurRepository utilisateurs;

    public CourrielService(JavaMailSender expediteur,
            @Value("${app.courriel.expediteur:plateforme-pfe@insta.td}") String adresseExpediteur,
            UtilisateurRepository utilisateurs) {
        this.expediteur = expediteur;
        this.adresseExpediteur = adresseExpediteur;
        this.utilisateurs = utilisateurs;
    }

    /** Un avis secondaire : envoyé sauf si son destinataire a choisi de ne pas le recevoir par e-mail. */
    public void envoyerSecondaire(String destinataire, String sujet, String texte) {
        boolean refuse = utilisateurs.findByEmail(Utilisateur.normaliserEmail(destinataire))
                .map(u -> !u.isCourrielsSecondaires()).orElse(false);
        if (refuse) {
            LOG.debug("E-mail « {} » non envoyé : le destinataire ne reçoit que les avis importants.", sujet);
            return;
        }
        envoyer(destinataire, sujet, texte);
    }

    public void envoyer(String destinataire, String sujet, String texte) {
        tenter(destinataire, sujet, texte);
    }

    /**
     * Envoie un e-mail important et dit si le serveur de messagerie l'a accepté (US-78). Accepté ne
     * veut pas dire reçu. Un échec est journalisé avec l'objet du message, sans l'adresse.
     */
    public boolean tenter(String destinataire, String sujet, String texte) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(adresseExpediteur);
        message.setTo(destinataire);
        message.setSubject(sujet);
        message.setText(texte);
        try {
            expediteur.send(message);
            return true;
        } catch (MailException e) {
            // Le type de l'erreur seulement : le message d'une erreur SMTP peut citer l'adresse.
            LOG.error("Échec de l'envoi de l'e-mail « {} » : {}", sujet, e.getClass().getSimpleName());
            return false;
        }
    }
}
