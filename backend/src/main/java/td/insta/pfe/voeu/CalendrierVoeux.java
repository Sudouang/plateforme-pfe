package td.insta.pfe.voeu;

import java.time.Instant;
import java.time.LocalDate;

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

/** Date limite des vœux d'une filière pour une année, fixée par son responsable (US-22). */
@Entity
@LieeAAnnee("annee")
@Table(name = "calendrier_voeux")
public class CalendrierVoeux {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    /** Dernier jour où les vœux sont modifiables, inclus. */
    @Column(name = "date_limite", nullable = false)
    private LocalDate dateLimite;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_decision", nullable = false)
    private Instant dateDecision;

    protected CalendrierVoeux() {
        // requis par JPA
    }

    public CalendrierVoeux(Filiere filiere, AnneeUniversitaire annee, LocalDate dateLimite, Utilisateur auteur) {
        this.filiere = filiere;
        this.annee = annee;
        fixer(dateLimite, auteur);
    }

    void fixer(LocalDate nouvelle, Utilisateur decideur) {
        this.dateLimite = nouvelle;
        this.auteur = decideur;
        this.dateDecision = Instant.now();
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

    public LocalDate getDateLimite() {
        return dateLimite;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDateDecision() {
        return dateDecision;
    }
}
