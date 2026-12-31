package td.insta.pfe.reprise;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.reprise.EvenementsReprise.AvisReinscription;
import td.insta.pfe.reprise.EvenementsReprise.AvisReprise;

/** Prévient d'une reprise, d'une réinscription ou de leur annulation (US-80). */
@Component
public class CourrielsReprise {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsReprise(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyer(AvisReprise a) {
        courriels.envoyerSecondaire(a.email(), titre(a) + " – Plateforme PFE INSTA", """
                Bonjour %s,

                %s

                %s/jalons
                """.formatted(a.prenom(), annonce(a), urlPublique));
    }

    @Async
    @TransactionalEventListener
    public void envoyer(AvisReinscription a) {
        courriels.envoyerSecondaire(a.email(), titre(a) + " – Plateforme PFE INSTA", """
                Bonjour %s,

                %s

                %s/voeux
                """.formatted(a.prenom(), annonce(a), urlPublique));
    }

    public static String titre(AvisReinscription a) {
        return a.annulee() ? "Réinscription annulée" : "Réinscription au PFE de " + a.annee();
    }

    public static String annonce(AvisReinscription a) {
        if (a.annulee()) {
            return "Votre réinscription au PFE de " + a.annee() + " en " + a.filiere() + " a été annulée. Votre ancien "
                    + "projet et son résultat restent inchangés.";
        }
        return "Vous êtes de nouveau dans les listes du PFE de " + a.annee() + " en " + a.filiere()
                + ". Vous prenez un nouveau sujet : classez vos vœux s'ils sont ouverts, seul ou en binôme. Votre "
                + "ancien projet et son résultat restent inchangés.";
    }

    public static String titre(AvisReprise a) {
        return a.annulee() ? "Reprise d'un projet de PFE annulée" : "Projet de PFE repris en " + a.annee();
    }

    /** Le même texte sert à l'e-mail et à la notification. */
    public static String annonce(AvisReprise a) {
        String projet = "« " + a.titre() + " »";
        if (a.annulee()) {
            return "La reprise du projet " + projet + (a.encadrant() ? " (" + a.etudiants() + ")" : "")
                    + " en " + a.annee() + " a été annulée."
                    + (a.anterieur() ? "" : " Le projet de " + a.anneeOrigine() + " reste inchangé.");
        }
        if (a.encadrant()) {
            return "Vous encadrez en " + a.annee() + " un projet de " + a.filiere() + " commencé en "
                    + a.anneeOrigine() + " et pas encore soutenu : " + projet + ", par " + a.etudiants() + ".";
        }
        return "Votre projet de " + a.anneeOrigine() + ", " + projet + ", continue en " + a.annee()
                + ". Encadrant : " + a.nomEncadrant() + "."
                + (a.etudiants() == null ? "" : " En binôme avec : " + a.etudiants() + ".")
                + " Vous n'avez pas de vœux à classer.";
    }
}
