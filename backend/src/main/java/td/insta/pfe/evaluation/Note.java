package td.insta.pfe.evaluation;

import java.math.BigDecimal;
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
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.soutenance.MembreJury;

/**
 * La note donnée par un membre du jury à un critère (US-50), de 0 à 20, au quart de point (H-33). Un
 * critère pas encore noté n'a pas de note : une case vide n'est jamais un zéro.
 */
@Entity
@LieeAAnnee("membre")
@Table(name = "note")
public class Note {

    static final BigDecimal MAX = BigDecimal.valueOf(20);
    static final BigDecimal PAS = new BigDecimal("0.25");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membre_jury_id", nullable = false, updatable = false)
    private MembreJury membre;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "critere_id", nullable = false, updatable = false)
    private Critere critere;

    @Column(nullable = false, precision = 4, scale = 2)
    private BigDecimal valeur;

    @Column(name = "date_modification", nullable = false)
    private Instant dateModification;

    protected Note() {
        // requis par JPA
    }

    Note(MembreJury membre, Critere critere, BigDecimal valeur, Instant date) {
        this.membre = membre;
        this.critere = critere;
        this.valeur = valeur;
        this.dateModification = date;
    }

    void modifier(BigDecimal valeur, Instant date) {
        this.valeur = valeur;
        this.dateModification = date;
    }

    /** Entre 0 et 20, par quarts de point. L'échelle d'abord : 1E-900000 coûterait cher à diviser. */
    static boolean estValide(BigDecimal valeur) {
        return valeur.signum() >= 0 && valeur.compareTo(MAX) <= 0
                && valeur.stripTrailingZeros().scale() <= PAS.scale() && valeur.remainder(PAS).signum() == 0;
    }

    public MembreJury getMembre() {
        return membre;
    }

    public Critere getCritere() {
        return critere;
    }

    public BigDecimal getValeur() {
        return valeur;
    }

    public Instant getDateModification() {
        return dateModification;
    }
}
