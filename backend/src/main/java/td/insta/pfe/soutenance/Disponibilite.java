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
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Plage horaire pendant laquelle une personne peut siéger à une soutenance (US-40, BF-17).
 *
 * <p>Propre à l'utilisateur et à l'année, commune à toutes les filières (hypothèse H-12) : une
 * même saisie vaut pour des créneaux de 45 min d'une filière et de 60 min d'une autre.
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "disponibilite")
public class Disponibilite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Column(name = "jour", nullable = false)
    private LocalDate date;

    @Column(name = "heure_debut", nullable = false)
    private LocalTime heureDebut;

    @Column(name = "heure_fin", nullable = false)
    private LocalTime heureFin;

    protected Disponibilite() {
        // requis par JPA
    }

    Disponibilite(Utilisateur utilisateur, AnneeUniversitaire annee, Plage plage) {
        this.utilisateur = utilisateur;
        this.annee = annee;
        this.date = plage.date();
        this.heureDebut = plage.debut();
        this.heureFin = plage.fin();
    }

    /** Vrai si le créneau tient entièrement dans la plage : c'est ce que vérifiera C-05 (US-41). */
    public boolean couvre(Creneau creneau) {
        return plage().contient(creneau.plage());
    }

    public Plage plage() {
        return new Plage(date, heureDebut, heureFin);
    }

    public Long getId() {
        return id;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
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
