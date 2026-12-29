package td.insta.pfe.reunion;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Compte rendu d'une réunion entre l'encadrant et le groupe d'un projet (US-30) : sa date, son
 * résumé et les tâches décidées.
 */
@Entity
@LieeAAnnee("projet")
@Table(name = "reunion")
public class Reunion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projet_id", nullable = false)
    private Projet projet;

    @Column(name = "date_reunion", nullable = false)
    private LocalDate dateReunion;

    @Column(nullable = false, length = 4000)
    private String resume;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cree_par", nullable = false)
    private Utilisateur creePar;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe = Instant.now();

    @Column(name = "modifie_le")
    private Instant modifieLe;

    @OneToMany(mappedBy = "reunion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordre")
    private List<TacheReunion> taches = new ArrayList<>();

    protected Reunion() {
        // requis par JPA
    }

    public Reunion(Projet projet, LocalDate dateReunion, String resume, Utilisateur creePar) {
        this.projet = projet;
        this.dateReunion = dateReunion;
        this.resume = resume;
        this.creePar = creePar;
    }

    /** Correction par l'encadrant : la date de modification est notée. */
    public void corriger(LocalDate nouvelleDate, String nouveauResume) {
        this.dateReunion = nouvelleDate;
        this.resume = nouveauResume;
        this.modifieLe = Instant.now();
    }

    /** Ajoute une tâche en fin de liste. */
    public TacheReunion ajouter(String libelle, LocalDate echeance) {
        TacheReunion t = new TacheReunion(this, taches.size(), libelle, echeance);
        taches.add(t);
        return t;
    }

    public Long getId() {
        return id;
    }

    public Projet getProjet() {
        return projet;
    }

    public LocalDate getDateReunion() {
        return dateReunion;
    }

    public String getResume() {
        return resume;
    }

    public Utilisateur getCreePar() {
        return creePar;
    }

    public Instant getCreeLe() {
        return creeLe;
    }

    public Instant getModifieLe() {
        return modifieLe;
    }

    public List<TacheReunion> getTaches() {
        return taches;
    }
}
