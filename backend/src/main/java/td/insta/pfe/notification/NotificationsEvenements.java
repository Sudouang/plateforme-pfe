package td.insta.pfe.notification;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import td.insta.pfe.affectation.EvenementsAffectation.AvisEncadrant;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEtudiant;
import td.insta.pfe.binome.BinomeService.InvitationCaduque;
import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
import td.insta.pfe.binome.BinomeService.ReponseInvitation;
import td.insta.pfe.binome.RegleBinomeService.InvitationAnnulee;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.evaluation.CourrielsResultats;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.livrable.LivrableDtos.LivrableDepose;
import td.insta.pfe.livrable.LivrableDtos.LivrableRelu;
import td.insta.pfe.livrable.StatutRelecture;
import td.insta.pfe.rappel.CourrielsRappels;
import td.insta.pfe.rappel.EcheanceProche;
import td.insta.pfe.reprise.CourrielsReprise;
import td.insta.pfe.reprise.EvenementsReprise.AvisReinscription;
import td.insta.pfe.reprise.EvenementsReprise.AvisReprise;
import td.insta.pfe.reunion.ReunionDtos.ReunionConsignee;
import td.insta.pfe.soutenance.EvenementsConvocations.ConvocationNotifiee;
import td.insta.pfe.sujet.SujetService.SujetDecide;
import td.insta.pfe.voeu.VoeuxService.VoeuxModifies;

/**
 * Chaque événement qui envoie un e-mail laisse aussi une notification dans l'application (US-32),
 * avec un lien vers la page concernée. Ces écouteurs sont synchrones : la notification est
 * enregistrée dans la même transaction que l'action qui la cause, et disparaît avec elle si
 * l'action échoue. Seuls les liens de mot de passe n'ont pas de notification : ils ne servent
 * qu'à qui n'est pas connecté.
 */
@Component
public class NotificationsEvenements {

    static final String BINOME = "/binome";
    static final String VOEUX = "/voeux";
    static final String JALONS = "/jalons";
    static final String REUNIONS = "/reunions";
    /** US-48 : convocations, avis aux non placés et avis de retrait mènent à cette page. */
    static final String MES_SOUTENANCES = "/soutenances/mes-soutenances";

    private final NotificationService service;

    public NotificationsEvenements(NotificationService service) {
        this.service = service;
    }

    @EventListener
    public void invitation(InvitationEnvoyee i) {
        service.notifier(i.email(), "Invitation à former un binôme",
                i.auteur() + " vous invite à former un binôme pour votre projet de fin d'études.", BINOME);
    }

    @EventListener
    public void annulation(InvitationAnnulee a) {
        service.notifier(a.email(), "Invitation annulée", "Votre invitation à " + a.invite()
                + " a été annulée : les binômes ne sont plus autorisés en filière " + a.filiere()
                + " pour l'année " + a.annee() + ".", BINOME);
    }

    @EventListener
    public void reponse(ReponseInvitation r) {
        String message;
        if (r.acceptee()) {
            message = r.invite() + " a accepté votre invitation : vous formez désormais un binôme.";
        } else if (r.motif() == null) {
            message = r.invite() + " a décliné votre invitation à former un binôme.";
        } else {
            message = r.invite() + " a décliné votre invitation : « " + r.motif() + " »";
        }
        service.notifier(r.email(), r.acceptee() ? "Invitation acceptée" : "Invitation déclinée", message, BINOME);
    }

    @EventListener
    public void caducite(InvitationCaduque c) {
        service.notifier(c.email(), "Invitation retirée", c.explication(), BINOME);
    }

    @EventListener
    public void voeux(VoeuxModifies m) {
        service.notifier(m.email(), "Vœux modifiés par votre binôme",
                m.auteur() + " a modifié votre classement de vœux.", VOEUX);
    }

    @EventListener
    public void avisEtudiant(AvisEtudiant a) {
        String sujet = "« " + a.sujet() + " »";
        String titre = switch (a.avis()) {
            case PUBLIE -> "Votre sujet de PFE";
            case SANS_SUJET -> "Pas encore de sujet pour vous";
            case ATTRIBUE -> "Un sujet de PFE vous a été attribué";
            case CHANGE -> "Votre sujet de PFE a changé";
            case RETIRE -> "Votre sujet de PFE vous a été retiré";
        };
        String message = switch (a.avis()) {
            case PUBLIE -> "L'affectation de " + a.filiere() + " est publiée. Votre sujet : " + sujet + ".";
            case SANS_SUJET -> "L'affectation de " + a.filiere() + " est publiée, mais aucun de vos vœux n'a pu "
                    + "vous être attribué. Le responsable vous attribuera un sujet prochainement.";
            case ATTRIBUE -> "Le responsable de " + a.filiere() + " vous a attribué le sujet " + sujet + ".";
            case CHANGE -> "Le responsable de " + a.filiere() + " a changé votre sujet. Nouveau sujet : " + sujet + ".";
            case RETIRE -> "Le responsable de " + a.filiere() + " vous a retiré le sujet " + sujet
                    + ". Il vous en attribuera un autre.";
        };
        service.notifier(a.email(), titre, message, VOEUX);
    }

    @EventListener
    public void avisEncadrant(AvisEncadrant a) {
        int n = a.projets().size();
        String titres = String.join(", ", a.projets().stream().map(p -> "« " + p.titre() + " »").toList());
        String titre = a.retrait() ? "Projet de PFE retiré"
                : n > 1 ? "Projets de PFE qui vous sont confiés" : "Projet de PFE qui vous est confié";
        String message = a.retrait()
                ? "Le responsable de " + a.filiere() + " a retiré " + titres + " des projets que vous encadrez."
                : "Vous encadrez " + (n > 1 ? "ces projets" : "ce projet") + " de " + a.filiere() + " : " + titres
                        + ".";
        service.notifier(a.email(), titre, message, JALONS);
    }

    @EventListener
    public void sujet(SujetDecide d) {
        String sujet = "Votre sujet « " + d.titre() + " »";
        service.notifier(d.email(), d.valide() ? "Sujet validé" : "Sujet refusé",
                d.valide() ? sujet + " a été validé par le responsable de filière."
                        : sujet + " a été refusé. Motif : " + d.motif(),
                "/sujets/" + d.sujetId());
    }

    @EventListener
    public void jalons(AvisJalons a) {
        String qui = a.encadrant() ? "des projets de " + a.filiere() + " que vous encadrez" : "de votre PFE";
        String n = a.calendrier().size() + " jalon" + (a.calendrier().size() > 1 ? "s" : "");
        service.notifier(a.email(),
                a.premiere() ? "Jalons de l'année " + a.annee() : "Jalons de l'année " + a.annee() + " modifiés",
                "Le responsable de " + a.filiere() + (a.premiere() ? " a fixé les jalons " : " a modifié les jalons ")
                        + qui + " (" + n + ").",
                JALONS);
    }

    @EventListener
    public void depot(LivrableDepose d) {
        String quoi = d.version() > 1 ? "la version " + d.version() + " du livrable" : "le livrable";
        String pour = d.encadrant() ? " du projet « " + d.projet() + " »" : " de votre projet";
        service.notifier(d.email(), "Livrable déposé : " + d.jalon() + (d.enRetard() ? " (en retard)" : ""),
                d.auteur() + " a déposé " + quoi + " « " + d.jalon() + " »" + pour + ".", JALONS);
    }

    @EventListener
    public void relecture(LivrableRelu r) {
        boolean valide = r.statut() == StatutRelecture.VALIDE;
        String message = r.encadrant() + (valide ? " a validé" : " demande de revoir") + " la version "
                + r.version() + " du livrable « " + r.jalon() + " »."
                + (r.commentaire() == null ? "" : " Commentaire : " + r.commentaire());
        service.notifier(r.email(), "Livrable " + (valide ? "validé" : "à revoir") + " : " + r.jalon(), message,
                JALONS);
    }

    @EventListener
    public void reunion(ReunionConsignee r) {
        int n = r.taches().size();
        String taches = n == 0 ? "Aucune tâche fixée." : n + " tâche" + (n > 1 ? "s" : "") + " à mener.";
        service.notifier(r.email(), "Réunion du " + Formats.date(r.date()),
                r.encadrant() + " a consigné la réunion sur votre projet « " + r.projet() + " ». " + taches,
                REUNIONS);
    }

    /** US-33 : rappel d'échéance à un étudiant dont le projet n'a encore rien déposé. */
    @EventListener
    public void echeance(EcheanceProche e) {
        service.notifier(e.email(), "Échéance le " + Formats.date(e.dateLimite()) + " : " + e.jalon(),
                "Votre projet « " + e.projet() + " » n'a encore déposé aucun livrable pour ce jalon, attendu "
                        + CourrielsRappels.dans(e.jours()) + ".",
                JALONS);
    }

    /**
     * US-78 : une seule notification par personne et par envoi, même après une reprise. US-48 : elle mène
     * à « Mes soutenances » ; les notifications déjà enregistrées gardent leur lien.
     */
    @EventListener
    public void convocation(ConvocationNotifiee c) {
        service.notifier(c.email(), c.titre(), c.message(), MES_SOUTENANCES);
    }

    /** US-80 : projet d'une année passée repris, ou reprise annulée. */
    @EventListener
    public void reprise(AvisReprise a) {
        service.notifier(a.email(), CourrielsReprise.titre(a), CourrielsReprise.annonce(a), JALONS);
    }

    /** US-80 : un étudiant qui a déjà soutenu est réinscrit, ou sa réinscription est annulée. */
    @EventListener
    public void reinscription(AvisReinscription a) {
        service.notifier(a.email(), CourrielsReprise.titre(a), CourrielsReprise.annonce(a), VOEUX);
    }

    /** US-52 : sans la note ; le lien mène à « Mes soutenances », où l'étudiant la lit (US-53). */
    @EventListener
    public void resultat(ResultatPublie r) {
        service.notifier(r.email(), "Résultat de votre soutenance publié", CourrielsResultats.annonce(r),
                MES_SOUTENANCES);
    }
}
