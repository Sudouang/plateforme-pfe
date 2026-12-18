package td.insta.pfe.affectation;

import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import td.insta.pfe.affectation.EvenementsAffectation.AvisEncadrant;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEtudiant;
import td.insta.pfe.auth.CourrielsMotDePasse;
import td.insta.pfe.courriel.CourrielService;

/** Prévient étudiants et encadrants de la publication de l'affectation et de ses ajustements (US-24). */
@Component
public class CourrielsAffectation {

    private static final String SIGNATURE = " – Plateforme PFE INSTA";

    private final CourrielService courriels;
    private final String urlPublique;

    public CourrielsAffectation(CourrielService courriels, @Value("${app.url-publique}") String urlPublique) {
        this.courriels = courriels;
        this.urlPublique = CourrielsMotDePasse.sansBarresFinales(urlPublique);
    }

    @Async
    @TransactionalEventListener
    public void envoyerAvisEtudiant(AvisEtudiant a) {
        String objet = switch (a.avis()) {
            case PUBLIE -> "Votre sujet de PFE";
            case SANS_SUJET -> "Affectation des sujets : pas encore de sujet pour vous";
            case ATTRIBUE -> "Un sujet de PFE vous a été attribué";
            case CHANGE -> "Votre sujet de PFE a changé";
            case RETIRE -> "Votre sujet de PFE vous a été retiré";
        };
        String debut = switch (a.avis()) {
            case PUBLIE -> "L'affectation des sujets de " + a.filiere() + " est publiée. Votre sujet :";
            case SANS_SUJET -> "L'affectation des sujets de " + a.filiere() + " est publiée, mais aucun de vos "
                    + "vœux n'a pu vous être attribué. Le responsable de votre filière vous attribuera un sujet "
                    + "prochainement ; vous serez prévenu par e-mail.";
            case ATTRIBUE -> "Le responsable de " + a.filiere() + " vous a attribué un sujet :";
            case CHANGE -> "Le responsable de " + a.filiere() + " a changé votre sujet. Votre nouveau sujet :";
            case RETIRE -> "Le responsable de " + a.filiere() + " vous a retiré le sujet « " + a.sujet()
                    + " ». Il vous en attribuera un autre ; vous serez prévenu par e-mail.";
        };
        StringBuilder texte = new StringBuilder("Bonjour ").append(a.prenom()).append(",\n\n").append(debut);
        if (a.avis() == EvenementsAffectation.Avis.PUBLIE || a.avis() == EvenementsAffectation.Avis.ATTRIBUE
                || a.avis() == EvenementsAffectation.Avis.CHANGE) {
            texte.append("\n\n« ").append(a.sujet()).append(" »\nEncadrant : ").append(a.encadrant());
            if (a.entreprise() != null) {
                texte.append(" (").append(a.entreprise()).append(")");
            }
            if (a.camarade() != null) {
                texte.append("\nEn binôme avec : ").append(a.camarade());
            }
        }
        texte.append("\n\n").append(urlPublique).append("/voeux\n");
        courriels.envoyerSecondaire(a.email(), objet + SIGNATURE, texte.toString());
    }

    @Async
    @TransactionalEventListener
    public void envoyerAvisEncadrant(AvisEncadrant a) {
        int n = a.projets().size();
        String liste = a.projets().stream().map(p -> "- « " + p.titre() + " » : " + p.etudiants())
                .collect(Collectors.joining("\n"));
        String objet = a.retrait() ? "Projet de PFE retiré"
                : n > 1 ? "Projets de PFE qui vous sont confiés" : "Projet de PFE qui vous est confié";
        String debut = a.retrait()
                ? "Le responsable de " + a.filiere() + " a retiré ce projet de ceux que vous encadrez :"
                : "Vous encadrez " + (n > 1 ? "ces projets" : "ce projet") + " de " + a.filiere() + " :";
        courriels.envoyerSecondaire(a.email(), objet + SIGNATURE, """
                Bonjour %s,

                %s

                %s

                %s
                """.formatted(a.prenom(), debut, liste, urlPublique));
    }
}
