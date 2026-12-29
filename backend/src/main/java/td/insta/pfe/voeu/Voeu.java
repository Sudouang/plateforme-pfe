package td.insta.pfe.voeu;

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
import td.insta.pfe.sujet.Sujet;

/** Un sujet classé par un groupe ; le rang 1 est le préféré (US-22). */
@Entity
@LieeAAnnee("liste")
@Table(name = "voeu")
public class Voeu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "liste_id", nullable = false)
    private ListeVoeux liste;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sujet_id", nullable = false)
    private Sujet sujet;

    @Column(nullable = false)
    private int rang;

    @Column(name = "date_saisie", nullable = false)
    private Instant dateSaisie = Instant.now();

    protected Voeu() {
        // requis par JPA
    }

    Voeu(ListeVoeux liste, Sujet sujet, int rang) {
        this.liste = liste;
        this.sujet = sujet;
        this.rang = rang;
    }

    public Long getId() {
        return id;
    }

    public Sujet getSujet() {
        return sujet;
    }

    public int getRang() {
        return rang;
    }

    public Instant getDateSaisie() {
        return dateSaisie;
    }
}
