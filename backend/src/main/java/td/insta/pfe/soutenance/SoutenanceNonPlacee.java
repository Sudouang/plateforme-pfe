package td.insta.pfe.soutenance;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
import td.insta.pfe.projet.Projet;

/**
 * Projet que l'algorithme n'a pas placé, et la contrainte qui bloque (cahier des charges, 6.5). Depuis
 * l'US-43, le constat vient de {@link DiagnosticNonPlacees} : cause principale, répartition des
 * créneaux et texte. Pour un planning généré avant, seul le motif est renseigné.
 */
@Entity
@LieeAAnnee("planning")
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

    @Column(nullable = false, length = 500)
    private String motif;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CauseNonPlacement cause;

    @Convert(converter = RepartitionConvertisseur.class)
    @Column(length = 300)
    private Repartition repartition;

    protected SoutenanceNonPlacee() {
        // requis par JPA
    }

    SoutenanceNonPlacee(Planning planning, Projet projet, DiagnosticNonPlacees.Constat constat) {
        this.planning = planning;
        this.projet = projet;
        this.motif = constat.motif();
        this.cause = constat.cause();
        this.repartition = constat.repartition();
    }

    public Projet getProjet() {
        return projet;
    }

    public String getMotif() {
        return motif;
    }

    /** {@code null} pour un planning généré avant l'US-43. */
    public CauseNonPlacement getCause() {
        return cause;
    }

    /** {@code null} pour un planning généré avant l'US-43. */
    public Repartition getRepartition() {
        return repartition;
    }
}
