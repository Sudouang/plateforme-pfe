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
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Trace d'un déplacement manuel (US-44) : qui a déplacé quelle soutenance, d'où vers où et quand.
 * Elle part avec son planning.
 */
@Entity
@Table(name = "ajustement_soutenance")
public class AjustementSoutenance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planning_id", nullable = false)
    private Planning planning;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projet_id", nullable = false)
    private Projet projet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ancien_creneau_id", nullable = false)
    private Creneau ancienCreneau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ancienne_salle_id", nullable = false)
    private Salle ancienneSalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nouveau_creneau_id", nullable = false)
    private Creneau nouveauCreneau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nouvelle_salle_id", nullable = false)
    private Salle nouvelleSalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_ajustement", nullable = false)
    private Instant date = Instant.now();

    protected AjustementSoutenance() {
        // requis par JPA
    }

    AjustementSoutenance(Planning planning, Soutenance avant, Creneau creneau, Salle salle, Utilisateur auteur) {
        this.planning = planning;
        this.projet = avant.getProjet();
        this.ancienCreneau = avant.getCreneau();
        this.ancienneSalle = avant.getSalle();
        this.nouveauCreneau = creneau;
        this.nouvelleSalle = salle;
        this.auteur = auteur;
    }

    public Projet getProjet() {
        return projet;
    }

    public Creneau getAncienCreneau() {
        return ancienCreneau;
    }

    public Salle getAncienneSalle() {
        return ancienneSalle;
    }

    public Creneau getNouveauCreneau() {
        return nouveauCreneau;
    }

    public Salle getNouvelleSalle() {
        return nouvelleSalle;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDate() {
        return date;
    }
}
