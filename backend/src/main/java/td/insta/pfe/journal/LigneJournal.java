package td.insta.pfe.journal;

import java.time.Instant;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Une action sensible (US-55) : qui, avec quel rôle à ce moment-là, quand et sur quoi. L'objet et le
 * détail sont des textes, pas des liens : ils restent lisibles si ce qu'ils citent disparaît. Une ligne ne
 * se modifie jamais.
 */
@Entity
@Immutable
@LieeAAnnee("annee")
@Table(name = "journal_action")
public class LigneJournal {

    static final int FILIERES_MAX = 255;
    static final int OBJET_MAX = 500;
    static final int DETAIL_MAX = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date_action", nullable = false)
    private Instant date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ActionJournal action;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_auteur", nullable = false, length = 30)
    private Role roleAuteur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Column(nullable = false, length = FILIERES_MAX)
    private String filieres;

    @Column(nullable = false, length = OBJET_MAX)
    private String objet;

    @Column(length = DETAIL_MAX)
    private String detail;

    protected LigneJournal() {
        // requis par JPA
    }

    LigneJournal(Instant date, ActionJournal action, Utilisateur auteur, AnneeUniversitaire annee, String filieres,
            String objet, String detail) {
        this.date = date;
        this.action = action;
        this.auteur = auteur;
        this.roleAuteur = auteur.getRole();
        this.annee = annee;
        this.filieres = couper(filieres, FILIERES_MAX);
        this.objet = couper(objet, OBJET_MAX);
        this.detail = couper(detail, DETAIL_MAX);
    }

    /** Un texte trop long est coupé : il ne doit jamais empêcher l'action elle-même. */
    static String couper(String texte, int max) {
        return texte == null || texte.length() <= max ? texte : texte.substring(0, max - 1) + "…";
    }

    public Long getId() {
        return id;
    }

    public Instant getDate() {
        return date;
    }

    public ActionJournal getAction() {
        return action;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Role getRoleAuteur() {
        return roleAuteur;
    }

    public AnneeUniversitaire getAnnee() {
        return annee;
    }

    public String getFilieres() {
        return filieres;
    }

    public String getObjet() {
        return objet;
    }

    public String getDetail() {
        return detail;
    }
}
