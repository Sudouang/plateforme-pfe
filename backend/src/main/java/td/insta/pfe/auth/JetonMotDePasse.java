package td.insta.pfe.auth;

import java.time.Instant;

import jakarta.persistence.Column;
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
import td.insta.pfe.annee.HorsAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/** Jeton à usage unique envoyé par e-mail pour choisir un mot de passe (US-09). */
@Entity
@HorsAnnee
@Table(name = "jeton_mot_de_passe")
public class JetonMotDePasse {

    public enum Type {
        /** Premier mot de passe d'un compte créé par l'administration. */
        ACTIVATION,
        /** Mot de passe oublié. */
        REINITIALISATION
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    /** Empreinte SHA-256 (hexadécimal) du jeton envoyé. */
    @Column(nullable = false, unique = true, length = 64)
    private String empreinte;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    @Column(nullable = false)
    private Instant expiration;

    @Column(name = "utilise_le")
    private Instant utiliseLe;

    protected JetonMotDePasse() {
        // requis par JPA
    }

    public JetonMotDePasse(Utilisateur utilisateur, String empreinte, Type type, Instant expiration) {
        this.utilisateur = utilisateur;
        this.empreinte = empreinte;
        this.type = type;
        this.expiration = expiration;
    }

    public boolean estValide(Instant maintenant) {
        return utiliseLe == null && maintenant.isBefore(expiration);
    }

    public void marquerUtilise(Instant maintenant) {
        this.utiliseLe = maintenant;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public Type getType() {
        return type;
    }

    public Instant getExpiration() {
        return expiration;
    }
}
