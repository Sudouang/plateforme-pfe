package td.insta.pfe.soutenance;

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

import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Une personne convoquée lors d'un envoi (US-78) : son type, l'état de son message et la date de
 * sa notification. Son adresse n'est pas recopiée : elle est lue sur son compte au moment d'envoyer.
 */
@Entity
@LieeAAnnee("envoi")
@Table(name = "convocation")
public class Convocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "envoi_id", nullable = false)
    private EnvoiConvocations envoi;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destinataire_id", nullable = false)
    private Utilisateur destinataire;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeConvocation type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutConvocation statut;

    @Column(name = "notifie_le")
    private Instant notifieLe;

    @Column(name = "tentee_le")
    private Instant tenteeLe;

    protected Convocation() {
        // requis par JPA
    }

    Convocation(EnvoiConvocations envoi, Utilisateur destinataire, TypeConvocation type) {
        this.envoi = envoi;
        this.destinataire = destinataire;
        this.type = type;
        this.statut = destinataire.isActif() ? StatutConvocation.A_ENVOYER : StatutConvocation.NON_CONVOQUE;
    }

    /** Remet le message dans la file : après un échec, ou pour un compte réactivé. */
    void aEnvoyer() {
        this.statut = StatutConvocation.A_ENVOYER;
    }

    void nonConvoque() {
        this.statut = StatutConvocation.NON_CONVOQUE;
    }

    void resultat(boolean accepte) {
        this.statut = accepte ? StatutConvocation.ACCEPTEE : StatutConvocation.ECHEC;
        this.tenteeLe = Instant.now();
    }

    void notifiee() {
        this.notifieLe = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public EnvoiConvocations getEnvoi() {
        return envoi;
    }

    public Utilisateur getDestinataire() {
        return destinataire;
    }

    public TypeConvocation getType() {
        return type;
    }

    public StatutConvocation getStatut() {
        return statut;
    }

    public Instant getNotifieLe() {
        return notifieLe;
    }

    public Instant getTenteeLe() {
        return tenteeLe;
    }
}
