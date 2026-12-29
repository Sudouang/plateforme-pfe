package td.insta.pfe.soutenance;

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
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Le retrait d'une publication (US-79, H-28) : la date et l'auteur de la publication retirée, ceux
 * du retrait, et son motif. Le motif est interne : seuls le responsable de la filière et
 * l'administrateur le lisent, et aucun e-mail, aucune notification ni aucun journal ne le reprend.
 * Le planning n'est gardé que par son identifiant, vidé s'il est supprimé : l'historique se lit par
 * filière et année.
 */
@Entity
@LieeAAnnee("anneeId")
@Table(name = "retrait_publication")
public class RetraitPublication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planning_id")
    private Long planningId;

    @Column(name = "filiere_id", nullable = false)
    private Long filiereId;

    @Column(name = "annee_id", nullable = false)
    private Long anneeId;

    @Column(name = "publie_le", nullable = false)
    private Instant publieLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "publie_par_id", nullable = false)
    private Utilisateur publiePar;

    @Column(name = "retire_le", nullable = false)
    private Instant retireLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "retire_par_id", nullable = false)
    private Utilisateur retirePar;

    @Column(nullable = false, length = 500)
    private String motif;

    protected RetraitPublication() {
        // requis par JPA
    }

    /** À créer avant de remettre le planning au brouillon, qui efface sa date de publication. */
    RetraitPublication(Planning planning, Utilisateur auteur, String motif, Instant date) {
        this.planningId = planning.getId();
        this.filiereId = planning.getFiliere().getId();
        this.anneeId = planning.getAnnee().getId();
        this.publieLe = planning.getPublieLe();
        this.publiePar = planning.getPubliePar();
        this.retireLe = date;
        this.retirePar = auteur;
        this.motif = motif;
    }

    public Long getId() {
        return id;
    }

    public Long getPlanningId() {
        return planningId;
    }

    public Long getFiliereId() {
        return filiereId;
    }

    public Long getAnneeId() {
        return anneeId;
    }

    public Instant getPublieLe() {
        return publieLe;
    }

    public Utilisateur getPubliePar() {
        return publiePar;
    }

    public Instant getRetireLe() {
        return retireLe;
    }

    public Utilisateur getRetirePar() {
        return retirePar;
    }

    public String getMotif() {
        return motif;
    }
}
