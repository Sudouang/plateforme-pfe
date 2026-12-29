package td.insta.pfe.soutenance;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Utilisateur;

/** Soutenance d'un projet : créneau, salle et jury (diagramme de classes, US-41). */
@Entity
@LieeAAnnee("planning")
@Table(name = "soutenance")
public class Soutenance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planning_id", nullable = false)
    private Planning planning;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projet_id", nullable = false, unique = true)
    private Projet projet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creneau_id", nullable = false)
    private Creneau creneau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "salle_id", nullable = false)
    private Salle salle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutSoutenance statut = StatutSoutenance.BROUILLON;

    /** Augmente à chaque enregistrement qui change une note : la validation s'y fie (US-52). */
    @Column(name = "version_notes", nullable = false)
    private long versionNotes;

    @OneToMany(mappedBy = "soutenance", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MembreJury> membres = new ArrayList<>();

    protected Soutenance() {
        // requis par JPA
    }

    Soutenance(Planning planning, Projet projet, Creneau creneau, Salle salle) {
        this.planning = planning;
        this.projet = projet;
        this.creneau = creneau;
        this.salle = salle;
    }

    /** Nouvelle place, jury conservé (US-44). */
    void deplacer(Creneau creneau, Salle salle) {
        this.creneau = creneau;
        this.salle = salle;
    }

    /** Le planning est publié : la soutenance est planifiée (US-45). */
    void planifier() {
        this.statut = StatutSoutenance.PLANIFIEE;
    }

    /** Après le retrait de la publication (US-79). */
    void remettreEnBrouillon() {
        this.statut = StatutSoutenance.BROUILLON;
    }

    /** Une note vient de changer (US-52) ; à appeler sous le verrou du planning, soutenance relue. */
    public void notesModifiees() {
        versionNotes++;
    }

    void ajouterMembre(Utilisateur utilisateur, RoleJury role) {
        membres.add(new MembreJury(this, utilisateur, role));
    }

    /** Retire un membre ; l'échange de deux rôles le recrée ensuite (US-76). */
    void retirerMembre(MembreJury membre) {
        membres.remove(membre);
    }

    /** L'instant où elle commence : date et heure du créneau, à l'heure de N'Djamena. */
    public Instant debut() {
        return LocalDateTime.of(creneau.getDate(), creneau.getHeureDebut()).atZone(Fuseau.TCHAD).toInstant();
    }

    /** L'heure de début est atteinte : le jury peut noter (US-50). */
    public boolean estCommencee(Instant maintenant) {
        return !maintenant.isBefore(debut());
    }

    public Long getId() {
        return id;
    }

    public Planning getPlanning() {
        return planning;
    }

    public Projet getProjet() {
        return projet;
    }

    public Creneau getCreneau() {
        return creneau;
    }

    public Salle getSalle() {
        return salle;
    }

    public StatutSoutenance getStatut() {
        return statut;
    }

    public long getVersionNotes() {
        return versionNotes;
    }

    public List<MembreJury> getMembres() {
        return membres;
    }
}
