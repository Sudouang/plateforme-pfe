package td.insta.pfe.binome;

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
 * Invitation d'un groupe à un camarade de la même filière (US-20), que l'invité accepte ou refuse
 * (US-21). Un groupe n'a qu'une invitation en attente à la fois : la colonne en_attente porte une
 * contrainte d'unicité.
 */
@Entity
@LieeAAnnee("groupe")
@Table(name = "invitation_binome")
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "groupe_id", nullable = false)
    private Groupe groupe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invite_id", nullable = false)
    private Utilisateur invite;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutInvitation statut = StatutInvitation.EN_ATTENTE;

    /** Vrai tant que l'invitation attend une réponse, vide ensuite. */
    @Column(name = "en_attente")
    private Boolean enAttente = Boolean.TRUE;

    @Column(name = "date_envoi", nullable = false)
    private Instant dateEnvoi = Instant.now();

    @Column(name = "date_reponse")
    private Instant dateReponse;

    /** Message facultatif de l'invité qui refuse, transmis à l'auteur. */
    @Column(name = "motif_refus", length = MOTIF_MAX)
    private String motifRefus;

    public static final int MOTIF_MAX = 500;

    protected Invitation() {
        // requis par JPA
    }

    public Invitation(Groupe groupe, Utilisateur invite) {
        this.groupe = groupe;
        this.invite = invite;
    }

    /**
     * L'invitation est retirée sans réponse : par son auteur, parce que la filière interdit les
     * binômes, ou parce que l'un des deux étudiants a formé un binôme avec quelqu'un d'autre.
     */
    public void annuler() {
        clore(StatutInvitation.ANNULEE);
    }

    void accepter() {
        clore(StatutInvitation.ACCEPTEE);
    }

    /** Refus de l'invité, avec un motif facultatif (vide = aucun). */
    void refuser(String motif) {
        clore(StatutInvitation.REFUSEE);
        motifRefus = motif == null || motif.isBlank() ? null : motif.strip();
    }

    private void clore(StatutInvitation fin) {
        if (statut != StatutInvitation.EN_ATTENTE) {
            throw new IllegalStateException("Invitation déjà close : " + statut);
        }
        statut = fin;
        enAttente = null;
        dateReponse = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Groupe getGroupe() {
        return groupe;
    }

    public Utilisateur getInvite() {
        return invite;
    }

    public StatutInvitation getStatut() {
        return statut;
    }

    public Instant getDateEnvoi() {
        return dateEnvoi;
    }

    public Instant getDateReponse() {
        return dateReponse;
    }

    public String getMotifRefus() {
        return motifRefus;
    }
}
