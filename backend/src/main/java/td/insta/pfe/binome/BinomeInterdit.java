package td.insta.pfe.binome;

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
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Décision d'une filière : pas de binôme cette année, chaque étudiant réalise son PFE seul. */
@Entity
@LieeAAnnee("annee")
@Table(name = "binome_interdit")
public class BinomeInterdit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_decision", nullable = false)
    private Instant dateDecision = Instant.now();

    protected BinomeInterdit() {
        // requis par JPA
    }

    public BinomeInterdit(Filiere filiere, AnneeUniversitaire annee, Utilisateur auteur) {
        this.filiere = filiere;
        this.annee = annee;
        this.auteur = auteur;
    }

    public Long getId() {
        return id;
    }

    public Filiere getFiliere() {
        return filiere;
    }

    public AnneeUniversitaire getAnnee() {
        return annee;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDateDecision() {
        return dateDecision;
    }
}
