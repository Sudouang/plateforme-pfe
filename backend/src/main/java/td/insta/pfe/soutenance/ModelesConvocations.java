package td.insta.pfe.soutenance;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.soutenance.DestinatairesConvocations.Destinataire;
import td.insta.pfe.soutenance.DestinatairesConvocations.Ligne;

/**
 * Textes des convocations (US-78, H-27) : e-mail et notification de chaque personne. Ils ne
 * contiennent que des noms, jamais l'adresse d'une autre personne.
 */
final class ModelesConvocations {

    static final String SIGNATURE = " – Plateforme PFE INSTA";
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H 'h' mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
            .withZone(Fuseau.TCHAD);

    /**
     * Ce qui est commun aux messages d'un planning.
     *
     * @param responsable nom du responsable de la filière, ou {@code null} si elle n'en a pas
     */
    record Contexte(String code, String filiere, Instant publieLe, String responsable, String urlPublique) {
    }

    record Message(String objet, String texte) {
    }

    record Avis(String titre, String message) {
    }

    private ModelesConvocations() {
    }

    static Message message(Destinataire d, Contexte ctx, boolean jamaisConnecte) {
        List<Ligne> lignes = d.lignes();
        StringBuilder t = new StringBuilder("Bonjour ").append(PlanningDtos.nom(d.personne())).append(",\n\n");
        t.append(introduction(d, ctx)).append("\n\n");
        if (d.type() != TypeConvocation.AVIS) {
            lignes.forEach(l -> t.append(bloc(l, d.type())));
            t.append('\n');
        }
        if (d.type() == TypeConvocation.EXTERNE) {
            t.append("Un examinateur de l'INSTA siège dans le jury à votre place : votre absence n'empêche pas "
                    + "la soutenance.\n\n");
        }
        t.append("Ce planning a été publié le ").append(DATE.format(ctx.publieLe())).append(".\n");
        t.append(contact(d.type(), ctx)).append('\n');
        if (jamaisConnecte) {
            // Sans connexion, rien ne dit si le mot de passe a été choisi : la phrase vaut dans les deux cas.
            t.append("\nVous ne vous êtes pas encore connecté(e) à la plateforme. Si votre lien d'activation a "
                    + "expiré, demandez-en un nouveau à l'administrateur.\n");
        }
        t.append('\n').append(ctx.urlPublique()).append("/\n");
        return new Message(objet(d, ctx) + SIGNATURE, t.toString());
    }

    static Avis avis(Destinataire d, Contexte ctx) {
        List<Ligne> lignes = d.lignes();
        Ligne l = lignes.getFirst();
        String detail = " Le détail figure dans l'e-mail de convocation.";
        return switch (d.type()) {
            case JURE -> new Avis("Convocation à un jury de soutenance", lignes.size() > 1
                    ? "Vous siégez au jury de " + lignes.size() + " soutenances de " + ctx.code() + ", à partir du "
                            + jour(lignes.getFirst().date()) + "." + detail
                    : resume(l) + " : jury de « " + l.projet() + " » (" + l.place().libelle + ")." + detail);
            case EXTERNE -> new Avis("Invitation à une soutenance", lignes.size() > 1
                    ? "Vous êtes invité(e) aux soutenances de " + lignes.size() + " projets que vous encadrez."
                            + detail
                    : resume(l) + " : soutenance de « " + l.projet() + " », que vous encadrez." + detail);
            case ETUDIANT -> new Avis("Votre soutenance est planifiée",
                    resume(l) + " : soutenance de « " + l.projet() + " »." + detail);
            case AVIS -> new Avis("Soutenance pas encore planifiée", "La soutenance de « " + l.projet()
                    + " » n'a pas pu être placée dans le planning publié de " + ctx.code() + ".");
        };
    }

    private static String objet(Destinataire d, Contexte ctx) {
        int n = d.lignes().size();
        Ligne l = d.lignes().getFirst();
        return switch (d.type()) {
            case JURE -> n > 1 ? "Convocation : " + n + " soutenances de PFE (" + ctx.code() + ")"
                    : "Convocation : soutenance de PFE le " + quand(l);
            case EXTERNE -> n > 1 ? "Invitation : " + n + " soutenances de PFE (" + ctx.code() + ")"
                    : "Invitation : soutenance de PFE le " + quand(l);
            case ETUDIANT -> "Convocation : votre soutenance de PFE le " + quand(l);
            case AVIS -> "Votre soutenance de PFE n'est pas encore planifiée";
        };
    }

    private static String introduction(Destinataire d, Contexte ctx) {
        int n = d.lignes().size();
        String filiere = "de la filière " + ctx.code() + " (" + ctx.filiere() + ")";
        return switch (d.type()) {
            case JURE -> "Vous êtes convoqué(e) au jury " + (n > 1 ? "de ces " + n + " soutenances" : "de cette soutenance")
                    + " de PFE " + filiere + " :";
            case EXTERNE -> "Vous encadrez " + (n > 1 ? "ces projets" : "ce projet") + " de PFE " + filiere
                    + " et vous êtes invité(e) à " + (n > 1 ? "leurs soutenances" : "sa soutenance") + " :";
            case ETUDIANT -> "Votre soutenance de PFE " + filiere + " est planifiée :";
            case AVIS -> "La soutenance de votre projet « " + d.lignes().getFirst().projet() + " » n'a pas encore "
                    + "de date : elle n'a pas pu être placée dans le planning " + filiere + ". Le responsable de la "
                    + "filière vous informera dès qu'elle sera planifiée.";
        };
    }

    private static String bloc(Ligne l, TypeConvocation type) {
        StringBuilder b = new StringBuilder("- ").append(capitale(jour(l.date()))).append(", de ")
                .append(HEURE.format(l.debut())).append(" à ").append(HEURE.format(l.fin())).append(", ")
                .append(l.salle()).append('\n');
        b.append("  Projet : « ").append(l.projet()).append(" »\n");
        b.append("  Étudiant").append(l.etudiants().size() > 1 ? "s" : "").append(" : ")
                .append(String.join(" et ", l.etudiants())).append('\n');
        if (type != TypeConvocation.ETUDIANT && l.place().libelle != null) {
            b.append("  Votre rôle : ").append(l.place().libelle).append('\n');
        }
        b.append("  Jury : ").append(String.join(", ", l.jury())).append('\n');
        return b.toString();
    }

    private static String contact(TypeConvocation type, Contexte ctx) {
        String debut = type == TypeConvocation.JURE || type == TypeConvocation.EXTERNE ? "Pour tout empêchement"
                : "Pour toute question";
        return ctx.responsable() == null
                ? debut + ", contactez l'administration de l'INSTA : la filière " + ctx.code()
                        + " n'a pas de responsable désigné."
                : debut + ", contactez " + ctx.responsable() + ", responsable de la filière " + ctx.code() + ".";
    }

    private static String quand(Ligne l) {
        return jour(l.date()) + " à " + HEURE.format(l.debut());
    }

    private static String resume(Ligne l) {
        return capitale(jour(l.date())) + " à " + heure(l.debut()) + ", " + l.salle();
    }

    private static String heure(LocalTime t) {
        return HEURE.format(t);
    }

    private static String jour(LocalDate d) {
        return JOUR.format(d);
    }

    private static String capitale(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
