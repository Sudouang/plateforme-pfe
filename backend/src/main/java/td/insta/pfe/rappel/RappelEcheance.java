package td.insta.pfe.rappel;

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
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.utilisateur.Utilisateur;

/** Rappel d'échéance envoyé à un étudiant pour un jalon (US-33) : jamais deux fois le même. */
@Entity
@LieeAAnnee("jalon")
@Table(name = "rappel_echeance")
public class RappelEcheance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jalon_id", nullable = false)
    private Jalon jalon;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "etudiant_id", nullable = false)
    private Utilisateur etudiant;

    @Column(name = "envoye_le", nullable = false)
    private Instant envoyeLe = Instant.now();

    protected RappelEcheance() {
        // requis par JPA
    }

    public RappelEcheance(Jalon jalon, Utilisateur etudiant) {
        this.jalon = jalon;
        this.etudiant = etudiant;
    }

    public Long getId() {
        return id;
    }

    public Instant getEnvoyeLe() {
        return envoyeLe;
    }
}
