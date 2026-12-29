package td.insta.pfe.annee;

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

import td.insta.pfe.utilisateur.Utilisateur;

/** Une année universitaire (US-13), par exemple 2025-2026. */
@Entity
@HorsAnnee
@Table(name = "annee_universitaire")
public class AnneeUniversitaire {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 9)
    private String libelle;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    /** TRUE pour l'année active, NULL sinon (voir la migration V6). */
    private Boolean active;

    /** Date de l'archivage, définitif (US-54) ; null tant que l'année n'est pas archivée. */
    @Column(name = "archivee_le")
    private Instant archiveeLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "archivee_par_id")
    private Utilisateur archiveePar;

    @Column(name = "date_creation", nullable = false, updatable = false)
    private Instant dateCreation = Instant.now();

    protected AnneeUniversitaire() {
        // requis par JPA
    }

    public AnneeUniversitaire(String libelle, LocalDate dateDebut, LocalDate dateFin) {
        appliquer(libelle, dateDebut, dateFin);
    }

    // Pas de méthode « final » dans une entité (règle Sonar java:S8947).
    public void modifier(String libelle, LocalDate dateDebut, LocalDate dateFin) {
        appliquer(libelle, dateDebut, dateFin);
    }

    private void appliquer(String libelle, LocalDate dateDebut, LocalDate dateFin) {
        this.libelle = libelle.trim();
        this.dateDebut = dateDebut;
        this.dateFin = dateFin;
    }

    public Long getId() {
        return id;
    }

    public String getLibelle() {
        return libelle;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }

    public boolean isActive() {
        return Boolean.TRUE.equals(active);
    }

    public boolean isArchivee() {
        return archiveeLe != null;
    }

    /** Pourquoi les sujets et les plannings de cette année ne se modifient pas, ou {@code null} (US-54). */
    public String raisonVerrou() {
        if (isArchivee()) {
            return AnneeArchiveeException.message(libelle);
        }
        return isActive() ? null : AnneeNonActiveException.message(libelle);
    }

    public Instant getArchiveeLe() {
        return archiveeLe;
    }

    public Utilisateur getArchiveePar() {
        return archiveePar;
    }

    /** Réservé au service, qui contrôle d'abord ce qui reste à finir. */
    void archiver(Utilisateur auteur, Instant date) {
        this.archiveePar = auteur;
        this.archiveeLe = date;
    }

    /** Réservé au service, qui désactive d'abord l'année précédente. */
    void activer() {
        this.active = Boolean.TRUE;
    }

    void desactiver() {
        this.active = null;
    }
}
