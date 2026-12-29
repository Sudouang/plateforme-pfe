package td.insta.pfe.notification;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/** Un avis dans l'application (US-32), doublant un courriel : titre, message court et page à ouvrir. */
@Entity
@HorsAnnee
@Table(name = "notification")
public class Notification {

    static final int TITRE_MAX = 150;
    static final int MESSAGE_MAX = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destinataire_id", nullable = false)
    private Utilisateur destinataire;

    @Column(nullable = false, length = TITRE_MAX)
    private String titre;

    @Column(nullable = false, length = MESSAGE_MAX)
    private String message;

    /** Chemin de la page concernée dans l'application, par exemple « /jalons ». */
    @Column(nullable = false, length = 200)
    private String lien;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "lue_le")
    private Instant lueLe;

    protected Notification() {
        // requis par JPA
    }

    public Notification(Utilisateur destinataire, String titre, String message, String lien) {
        this.destinataire = destinataire;
        this.titre = tronquer(titre, TITRE_MAX);
        this.message = tronquer(message, MESSAGE_MAX);
        this.lien = lien;
    }

    /** Coupe un texte trop long en le terminant par « … ». */
    static String tronquer(String texte, int max) {
        String t = texte.strip();
        return t.length() <= max ? t : t.substring(0, max - 1).stripTrailing() + "…";
    }

    /** @return faux si elle était déjà lue */
    public boolean marquerLue() {
        if (lueLe != null) {
            return false;
        }
        lueLe = Instant.now();
        return true;
    }

    public Long getId() {
        return id;
    }

    public Utilisateur getDestinataire() {
        return destinataire;
    }

    public String getTitre() {
        return titre;
    }

    public String getMessage() {
        return message;
    }

    public String getLien() {
        return lien;
    }

    public Instant getCreeLe() {
        return creeLe;
    }

    public Instant getLueLe() {
        return lueLe;
    }
}
