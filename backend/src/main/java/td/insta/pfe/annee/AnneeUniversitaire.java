package td.insta.pfe.annee;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Une année universitaire (US-13), par exemple 2025-2026. */
@Entity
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

    /** Réservé au service, qui désactive d'abord l'année précédente. */
    void activer() {
        this.active = Boolean.TRUE;
    }

    void desactiver() {
        this.active = null;
    }
}
