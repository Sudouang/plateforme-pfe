package td.insta.pfe.compte;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Moyenne d'un étudiant pour une année (US-23), saisie ou importée par le responsable de sa
 * filière. Elle classe les groupes à l'affectation des sujets.
 */
@Entity
@LieeAAnnee("anneeId")
@Table(name = "moyenne_etudiant")
public class MoyenneEtudiant {

    /** Bornes d'une moyenne sur 20, deux décimales au plus. */
    public static final BigDecimal MIN = BigDecimal.ZERO;
    public static final BigDecimal MAX = BigDecimal.valueOf(20);
    public static final int DECIMALES = 2;

    @Embeddable
    public static class Cle implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "etudiant_id")
        private Long etudiantId;

        @Column(name = "annee_id")
        private Long anneeId;

        protected Cle() {
            // requis par JPA
        }

        public Cle(Long etudiantId, Long anneeId) {
            this.etudiantId = etudiantId;
            this.anneeId = anneeId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Cle c && Objects.equals(etudiantId, c.etudiantId) && Objects.equals(anneeId, c.anneeId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(etudiantId, anneeId);
        }
    }

    @EmbeddedId
    private Cle cle;

    @Column(nullable = false, precision = 4, scale = 2)
    private BigDecimal moyenne;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "saisie_par", nullable = false)
    private Utilisateur saisiePar;

    @Column(name = "saisie_le", nullable = false)
    private Instant saisieLe;

    protected MoyenneEtudiant() {
        // requis par JPA
    }

    public MoyenneEtudiant(Long etudiantId, Long anneeId, BigDecimal moyenne, Utilisateur auteur) {
        this.cle = new Cle(etudiantId, anneeId);
        changer(moyenne, auteur);
    }

    public void changer(BigDecimal moyenne, Utilisateur auteur) {
        if (!valide(moyenne)) {
            throw new IllegalArgumentException("Moyenne hors bornes : " + moyenne);
        }
        this.moyenne = moyenne.setScale(DECIMALES);
        this.saisiePar = auteur;
        this.saisieLe = Instant.now();
    }

    /** Entre 0 et 20, deux décimales au plus. */
    public static boolean valide(BigDecimal moyenne) {
        return moyenne != null && moyenne.compareTo(MIN) >= 0 && moyenne.compareTo(MAX) <= 0
                && moyenne.stripTrailingZeros().scale() <= DECIMALES;
    }

    public Long getEtudiantId() {
        return cle.etudiantId;
    }

    public Long getAnneeId() {
        return cle.anneeId;
    }

    public BigDecimal getMoyenne() {
        return moyenne;
    }

    public Utilisateur getSaisiePar() {
        return saisiePar;
    }

    public Instant getSaisieLe() {
        return saisieLe;
    }
}
