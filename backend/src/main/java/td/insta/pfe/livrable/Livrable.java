package td.insta.pfe.livrable;

import java.time.Instant;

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
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Une version d'un livrable (US-27) : le fichier qu'un membre du groupe a déposé pour un jalon.
 * Le fichier lui-même est rangé dans le stockage S3 sous {@link #getCleStockage()}.
 */
@Entity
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

    /** Déposé après la fin du jour limite du jalon, heure de N'Djamena. */
    public boolean isEnRetard() {
        return deposeLe.atZone(Fuseau.TCHAD).toLocalDate().isAfter(jalon.getDateLimite());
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
}
