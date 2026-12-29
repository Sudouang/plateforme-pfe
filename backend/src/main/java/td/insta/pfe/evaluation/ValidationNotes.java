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
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * La validation des notes d'une soutenance (US-52) : la note finale figée, son auteur et sa date. Une
 * validation annulée est gardée avec l'auteur, la date et le motif de l'annulation ; une nouvelle
 * validation crée une autre ligne. Une fois publiée, elle ne s'annule plus.
 */
@Entity
@LieeAAnnee("soutenance")
@Table(name = "validation_notes")
public class ValidationNotes {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "soutenance_id", nullable = false, updatable = false)
    private Soutenance soutenance;

    @Column(name = "note_finale", nullable = false, updatable = false, precision = 4, scale = 2)
    private BigDecimal noteFinale;

    @Column(name = "validee_le", nullable = false, updatable = false)
    private Instant valideeLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "validee_par_id", nullable = false, updatable = false)
    private Utilisateur valideePar;

    /** TRUE ou NULL, jamais FALSE : la base refuse ainsi deux validations en cours. */
    @Column
    private Boolean active = Boolean.TRUE;

    @Column(name = "annulee_le")
    private Instant annuleeLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "annulee_par_id")
    private Utilisateur annuleePar;

    @Column(length = 500)
    private String motif;

    @Column(name = "publiee_le")
    private Instant publieeLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publiee_par_id")
    private Utilisateur publieePar;

    protected ValidationNotes() {
        // requis par JPA
    }

    ValidationNotes(Soutenance soutenance, BigDecimal noteFinale, Utilisateur auteur, Instant date) {
        this.soutenance = soutenance;
        this.noteFinale = noteFinale;
        this.valideePar = auteur;
        this.valideeLe = date;
    }

    void annuler(Utilisateur auteur, String motif, Instant date) {
        this.active = null;
        this.annuleePar = auteur;
        this.annuleeLe = date;
        this.motif = motif;
    }

    void publier(Utilisateur auteur, Instant date) {
        this.publieePar = auteur;
        this.publieeLe = date;
    }

    public Long getId() {
        return id;
    }

    public Soutenance getSoutenance() {
        return soutenance;
    }

    public BigDecimal getNoteFinale() {
        return noteFinale;
    }

    public Instant getValideeLe() {
        return valideeLe;
    }

    public Utilisateur getValideePar() {
        return valideePar;
    }

    public boolean estActive() {
        return Boolean.TRUE.equals(active);
    }

    public Instant getPublieeLe() {
        return publieeLe;
    }

    public Utilisateur getPublieePar() {
        return publieePar;
    }

    public Instant getAnnuleeLe() {
        return annuleeLe;
    }

    public Utilisateur getAnnuleePar() {
        return annuleePar;
    }

    public String getMotif() {
        return motif;
    }
}
