package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import td.insta.pfe.annee.LieeAAnnee;

/**
 * Créneau de soutenance généré pour la période d'une filière (US-39). Commun à toutes les salles
 * (hypothèse H-08) : la salle est choisie par le planning.
 */
@Entity
@LieeAAnnee("periode")
@Table(name = "creneau")
public class Creneau {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "periode_id", nullable = false)
    private PeriodeSoutenance periode;

    @Column(name = "jour", nullable = false)
    private LocalDate date;

    @Column(name = "heure_debut", nullable = false)
    private LocalTime heureDebut;

    @Column(name = "heure_fin", nullable = false)
    private LocalTime heureFin;

    protected Creneau() {
        // requis par JPA
    }

    Creneau(PeriodeSoutenance periode, Plage plage) {
        this.periode = periode;
        this.date = plage.date();
        this.heureDebut = plage.debut();
        this.heureFin = plage.fin();
    }

    /**
     * Vrai si les deux créneaux ont lieu le même jour à des heures qui se recouvrent, quelle que
     * soit leur filière (diagramme de classes). Les contraintes C-03 et C-04 du planning
     * (US-41, US-42) doivent s'en servir plutôt que de comparer les identifiants.
     */
    public boolean chevauche(Creneau autre) {
        return plage().chevauche(autre.plage());
    }

    public Plage plage() {
        return new Plage(date, heureDebut, heureFin);
    }

    public Long getId() {
        return id;
    }

    public PeriodeSoutenance getPeriode() {
        return periode;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getHeureDebut() {
        return heureDebut;
    }

    public LocalTime getHeureFin() {
        return heureFin;
    }
}
