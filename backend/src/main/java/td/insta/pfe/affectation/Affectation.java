package td.insta.pfe.affectation;

import java.math.BigDecimal;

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
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.sujet.Sujet;

/**
 * Sort d'un groupe à l'affectation (US-23) : son ordre de passage, la moyenne qui l'a classé et le
 * sujet obtenu avec son rang dans ses vœux. Sans sujet quand aucun de ses vœux n'était libre. Le
 * responsable peut ensuite changer le sujet à la main (US-24).
 */
@Entity
@LieeAAnnee("campagne")
@Table(name = "affectation")
public class Affectation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campagne_id", nullable = false)
    private CampagneAffectation campagne;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "groupe_id", nullable = false, unique = true)
    private Groupe groupe;

    @Column(nullable = false)
    private int ordre;

    /** Moyenne du groupe ; null pour un groupe sans vœux dont un membre n'a pas de moyenne. */
    @Column(precision = 5, scale = 3)
    private BigDecimal moyenne;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sujet_id", unique = true)
    private Sujet sujet;

    @Column(name = "rang_voeu")
    private Integer rangVoeu;

    /** Sujet choisi à la main par le responsable (US-24). */
    @Column(nullable = false)
    private boolean manuel;

    /** Groupe qui n'avait classé aucun sujet, ajouté au résultat par le responsable (US-25). */
    @Column(name = "sans_voeux", nullable = false)
    private boolean sansVoeux;

    protected Affectation() {
        // requis par JPA
    }

    Affectation(CampagneAffectation campagne, Groupe groupe, int ordre, BigDecimal moyenne, Sujet sujet,
            Integer rangVoeu) {
        this.campagne = campagne;
        this.groupe = groupe;
        this.ordre = ordre;
        this.moyenne = moyenne;
        this.sujet = sujet;
        this.rangVoeu = rangVoeu;
    }

    /** Ligne d'un groupe sans vœux, en fin de résultat, que le responsable va pourvoir d'un sujet. */
    static Affectation sansVoeux(CampagneAffectation campagne, Groupe groupe, int ordre, BigDecimal moyenne) {
        Affectation a = new Affectation(campagne, groupe, ordre, moyenne, null, null);
        a.sansVoeux = true;
        return a;
    }

    /** Ajustement du responsable : un sujet (ou aucun) et son rang dans les vœux, null s'il n'y figure pas. */
    void ajuster(Sujet nouveau, Integer rang) {
        this.sujet = nouveau;
        this.rangVoeu = nouveau == null ? null : rang;
        this.manuel = true;
    }

    public Long getId() {
        return id;
    }

    public CampagneAffectation getCampagne() {
        return campagne;
    }

    public Groupe getGroupe() {
        return groupe;
    }

    public int getOrdre() {
        return ordre;
    }

    public BigDecimal getMoyenne() {
        return moyenne;
    }

    public Sujet getSujet() {
        return sujet;
    }

    public Integer getRangVoeu() {
        return rangVoeu;
    }

    public boolean isSansVoeux() {
        return sansVoeux;
    }

    public boolean isManuel() {
        return manuel;
    }
}
