package td.insta.pfe.livrable;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.livrable.LivrableDtos.LivrableDepose;

/** Annonce un dépôt de livrable à l'encadrant du projet et au camarade de binôme (US-27). */
@Component
public class CourrielsLivrables {

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsLivrables(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyer(LivrableDepose d) {
        String objet = "Livrable déposé : " + d.jalon() + (d.enRetard() ? " (en retard)" : "");
        String quoi = d.version() > 1 ? "une nouvelle version (v" + d.version() + ") du livrable" : "le livrable";
        String pour = d.encadrant() ? " du projet « " + d.projet() + " » que vous encadrez" : " de votre projet";
        String retard = d.enRetard() ? "\n\nCe dépôt est arrivé après la date limite du jalon." : "";
        courriels.envoyer(d.email(), objet + " – Plateforme PFE INSTA", """
                Bonjour %s,

                %s a déposé %s « %s »%s.
                Fichier : %s%s

                %s/jalons
                """.formatted(d.prenom(), d.auteur(), quoi, d.jalon(), pour, d.nomFichier(), retard, urlPublique));
    }
}
