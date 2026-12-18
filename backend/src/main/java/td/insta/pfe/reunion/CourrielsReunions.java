package td.insta.pfe.reunion;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.reunion.ReunionDtos.ReunionConsignee;
import td.insta.pfe.reunion.ReunionDtos.TacheAnnoncee;

/** Annonce aux membres du groupe la réunion que l'encadrant vient de consigner (US-30). */
@Component
public class CourrielsReunions {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsReunions(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyer(ReunionConsignee r) {
        String date = DATE.format(r.date());
        String taches = r.taches().isEmpty() ? "Aucune tâche n'a été fixée."
                : "Tâches à mener :\n" + r.taches().stream().map(CourrielsReunions::ligne)
                        .collect(Collectors.joining("\n"));
        courriels.envoyerSecondaire(r.email(), "Réunion du " + date + " – Plateforme PFE INSTA", """
                Bonjour %s,

                %s a consigné la réunion du %s sur votre projet « %s ».

                Résumé :
                %s

                %s

                %s/reunions
                """.formatted(r.prenom(), r.encadrant(), date, r.projet(), r.resume(), taches, urlPublique));
    }

    private static String ligne(TacheAnnoncee t) {
        return "- " + t.libelle() + (t.echeance() == null ? "" : " (pour le " + DATE.format(t.echeance()) + ")");
    }
}
