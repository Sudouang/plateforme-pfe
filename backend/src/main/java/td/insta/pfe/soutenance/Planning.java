package td.insta.pfe.soutenance;

import java.time.Instant;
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
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Planning des soutenances d'une filière pour l'année (US-41) : brouillon jusqu'à sa publication. */
@Entity
@Table(name = "planning")
public class Planning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Algorithme algorithme;

    @Column(name = "duree_ms", nullable = false)
    private long dureeMs;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_generation", nullable = false)
    private Instant dateGeneration = Instant.now();

    @OneToMany(mappedBy = "planning", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Soutenance> soutenances = new ArrayList<>();

    @OneToMany(mappedBy = "planning", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<SoutenanceNonPlacee> nonPlacees = new ArrayList<>();

    protected Planning() {
        // requis par JPA
    }

    Planning(Filiere filiere, AnneeUniversitaire annee, Algorithme algorithme, long dureeMs, Utilisateur auteur) {
        this.filiere = filiere;
        this.annee = annee;
        this.algorithme = algorithme;
        this.dureeMs = dureeMs;
        this.auteur = auteur;
    }

    void ajouter(Soutenance soutenance) {
        soutenances.add(soutenance);
    }

    void ajouter(SoutenanceNonPlacee nonPlacee) {
        nonPlacees.add(nonPlacee);
    }

    public Long getId() {
        return id;
    }

    public Filiere getFiliere() {
        return filiere;
    }

    public Algorithme getAlgorithme() {
        return algorithme;
    }

    public long getDureeMs() {
        return dureeMs;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDateGeneration() {
        return dateGeneration;
    }

    public List<Soutenance> getSoutenances() {
        return soutenances;
    }

    public List<SoutenanceNonPlacee> getNonPlacees() {
        return nonPlacees;
    }
}
