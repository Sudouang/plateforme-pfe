package td.insta.pfe.livrable;

import java.time.Instant;
import java.util.Objects;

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
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Une version d'un livrable (US-27) : le fichier qu'un membre du groupe a déposé pour un jalon,
 * et la relecture de l'encadrant (US-29).
 * Le fichier lui-même est rangé dans le stockage S3 sous {@link #getCleStockage()}.
 */
@Entity
@LieeAAnnee("projet")
@Table(name = "livrable")
public class Livrable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projet_id", nullable = false)
    private Projet projet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jalon_id", nullable = false)
    private Jalon jalon;

    @Column(nullable = false)
    private int version;

    @Column(name = "nom_fichier", nullable = false)
    private String nomFichier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Format format;

    @Column(nullable = false)
    private long taille;

    @Column(name = "cle_stockage", nullable = false, unique = true)
    private String cleStockage;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "depose_par", nullable = false)
    private Utilisateur deposePar;

    @Column(name = "depose_le", nullable = false)
    private Instant deposeLe = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatutRelecture statut = StatutRelecture.EN_ATTENTE;

    @Column(length = 2000)
    private String commentaire;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "relu_par")
    private Utilisateur reluPar;

    @Column(name = "relu_le")
    private Instant reluLe;

    protected Livrable() {
        // requis par JPA
    }

    public Livrable(Projet projet, Jalon jalon, int version, String nomFichier, Format format, long taille,
            String cleStockage, Utilisateur deposePar) {
        this.projet = projet;
        this.jalon = jalon;
        this.version = version;
        this.nomFichier = nomFichier;
        this.format = format;
        this.taille = taille;
        this.cleStockage = cleStockage;
        this.deposePar = deposePar;
    }

    /**
     * L'encadrant pose son statut (US-29) ; « commentaire » est déjà nettoyé et vaut null s'il est vide.
     *
     * @return faux si rien ne change (même statut, même commentaire)
     */
    public boolean relire(StatutRelecture nouveau, String texte, Utilisateur encadrant) {
        if (nouveau == statut && Objects.equals(texte, commentaire)) {
            return false;
        }
        statut = nouveau;
        commentaire = texte;
        reluPar = encadrant;
        reluLe = Instant.now();
        return true;
    }

    /**
     * Déposé après la fin du jour limite du jalon, heure de N'Djamena. Un jalon déjà passé quand le projet a
     * été repris n'est pas un retard (US-80).
     */
    public boolean isEnRetard() {
        return projet.doitRespecter(jalon.getDateLimite()) && deposeLe.atZone(Fuseau.TCHAD).toLocalDate().isAfter(jalon.getDateLimite());
    }

    public Long getId() {
        return id;
    }

    public Projet getProjet() {
        return projet;
    }

    public Jalon getJalon() {
        return jalon;
    }

    public int getVersion() {
        return version;
    }

    public String getNomFichier() {
        return nomFichier;
    }

    public Format getFormat() {
        return format;
    }

    public long getTaille() {
        return taille;
    }

    public String getCleStockage() {
        return cleStockage;
    }

    public Utilisateur getDeposePar() {
        return deposePar;
    }

    public Instant getDeposeLe() {
        return deposeLe;
    }

    public StatutRelecture getStatut() {
        return statut;
    }

    public String getCommentaire() {
        return commentaire;
    }

    public Utilisateur getReluPar() {
        return reluPar;
    }

    public Instant getReluLe() {
        return reluLe;
    }
}
