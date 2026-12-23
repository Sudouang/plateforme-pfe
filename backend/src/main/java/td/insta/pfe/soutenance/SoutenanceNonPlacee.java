package td.insta.pfe.soutenance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import td.insta.pfe.projet.Projet;

/** Projet que l'algorithme n'a pas pu placer, et la contrainte qui bloque (cahier des charges, 6.5). */
@Entity
@Table(name = "soutenance_non_placee")
public class SoutenanceNonPlacee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planning_id", nullable = false)
    private Planning planning;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projet_id", nullable = false)
    private Projet projet;

    @Column(nullable = false, length = 255)
    private String motif;

    protected SoutenanceNonPlacee() {
        // requis par JPA
    }

    SoutenanceNonPlacee(Planning planning, Projet projet, String motif) {
        this.planning = planning;
        this.projet = projet;
        this.motif = motif;
    }

    public Projet getProjet() {
        return projet;
    }

    public String getMotif() {
        return motif;
    }
}
