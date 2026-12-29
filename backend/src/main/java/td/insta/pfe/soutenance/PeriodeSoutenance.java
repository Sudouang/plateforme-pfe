package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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

/**
 * Période des soutenances d'une filière pour une année (US-39, BF-16) : dates, horaires de la
 * journée, durée d'une soutenance, jours retenus et pause de midi facultative. Une seule par
 * filière et par année (hypothèse H-07).
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "periode_soutenance")
public class PeriodeSoutenance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    @Column(name = "heure_debut", nullable = false)
    private LocalTime heureDebut;

    @Column(name = "heure_fin", nullable = false)
    private LocalTime heureFin;

    @Column(name = "duree_minutes", nullable = false)
    private int dureeMinutes;

    @Convert(converter = Jours.class)
    @Column(nullable = false, length = 70)
    private Set<DayOfWeek> jours;

    @Column(name = "pause_debut")
    private LocalTime pauseDebut;

    @Column(name = "pause_fin")
    private LocalTime pauseFin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_decision", nullable = false)
    private Instant dateDecision;

    protected PeriodeSoutenance() {
        // requis par JPA
    }

    public PeriodeSoutenance(Filiere filiere, AnneeUniversitaire annee, Reglages reglages, Utilisateur auteur) {
        this.filiere = filiere;
        this.annee = annee;
        regler(reglages, auteur);
    }

    void regler(Reglages r, Utilisateur decideur) {
        this.dateDebut = r.dateDebut();
        this.dateFin = r.dateFin();
        this.heureDebut = r.heureDebut();
        this.heureFin = r.heureFin();
        this.dureeMinutes = r.dureeMinutes();
        this.jours = EnumSet.copyOf(r.jours());
        this.pauseDebut = r.pauseDebut();
        this.pauseFin = r.pauseFin();
        this.auteur = decideur;
        this.dateDecision = Instant.now();
    }

    public Reglages reglages() {
        return new Reglages(dateDebut, dateFin, heureDebut, heureFin, dureeMinutes, jours, pauseDebut, pauseFin);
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
