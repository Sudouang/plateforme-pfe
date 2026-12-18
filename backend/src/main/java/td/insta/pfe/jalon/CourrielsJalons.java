package td.insta.pfe.jalon;

import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.jalon.EvenementsJalons.LigneCalendrier;

/** Prévient étudiants et encadrants d'une filière que ses jalons sont définis ou modifiés (US-26). */
@Component
public class CourrielsJalons {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsJalons(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyer(AvisJalons a) {
        String objet = a.premiere() ? "Jalons de l'année " + a.annee() : "Jalons de l'année " + a.annee() + " modifiés";
        String qui = a.encadrant() ? "des projets de " + a.filiere() + " que vous encadrez" : "de votre PFE";
        String debut = a.premiere()
                ? "Le responsable de " + a.filiere() + " a fixé les jalons " + qui + " :"
                : "Le responsable de " + a.filiere() + " a modifié les jalons " + qui + ". Nouveau calendrier :";
        String calendrier = a.calendrier().isEmpty() ? "(aucun jalon pour le moment)"
                : a.calendrier().stream().map(l -> ligne(l, a.premiere())).collect(Collectors.joining("\n"));
        StringBuilder texte = new StringBuilder("Bonjour ").append(a.prenom()).append(",\n\n").append(debut)
                .append("\n\n").append(calendrier);
        if (!a.supprimes().isEmpty()) {
            texte.append("\n\nJalon").append(a.supprimes().size() > 1 ? "s retirés : " : " retiré : ")
                    .append(a.supprimes().stream().map(n -> "« " + n + " »").collect(Collectors.joining(", ")))
                    .append(".");
        }
        texte.append("\n\n").append(urlPublique).append("/jalons\n");
        courriels.envoyerSecondaire(a.email(), objet + " – Plateforme PFE INSTA", texte.toString());
    }

    static String ligne(LigneCalendrier l, boolean premiere) {
        String marque = premiere || l.changement() == null ? ""
                : switch (l.changement()) {
                    case NOUVEAU -> " (nouveau)";
                    case MODIFIE -> " (modifié)";
                };
        return "- " + Formats.date(l.dateLimite()) + " : " + l.nom() + marque;
    }
}
