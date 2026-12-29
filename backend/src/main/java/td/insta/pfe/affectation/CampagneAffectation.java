package td.insta.pfe.affectation;

import java.time.Instant;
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
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Dernier lancement de l'affectation d'une filière pour une année (US-23). Relancer remplace le
 * précédent, tant qu'elle n'est pas publiée (US-24). La graine du tirage au sort est gardée pour
 * rejouer et justifier le résultat.
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "campagne_affectation")
public class CampagneAffectation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Column(nullable = false)
    private long graine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lancee_par", nullable = false)
    private Utilisateur lanceePar;

    @Column(name = "lancee_le", nullable = false)
    private Instant lanceeLe = Instant.now();

    @Column(name = "duree_ms", nullable = false)
    private long dureeMs;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publiee_par")
    private Utilisateur publieePar;

    @Column(name = "publiee_le")
    private Instant publieeLe;

    @OneToMany(mappedBy = "campagne", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordre")
    private List<Affectation> affectations = new ArrayList<>();

    protected CampagneAffectation() {
        // requis par JPA
    }

    CampagneAffectation(Filiere filiere, AnneeUniversitaire annee, long graine, Utilisateur lanceePar) {
        this.filiere = filiere;
        this.annee = annee;
        this.graine = graine;
        this.lanceePar = lanceePar;
    }

    void ajouter(Affectation a) {
        affectations.add(a);
    }

    void terminer(long dureeMs) {
        this.dureeMs = dureeMs;
    }

    /** Publication (US-24) : les projets sont créés ; on n'ajuste plus qu'un groupe à la fois. */
    void publier(Utilisateur responsable) {
        this.publieePar = responsable;
        this.publieeLe = Instant.now();
    }

    public boolean estPubliee() {
        return publieeLe != null;
    }

    public Long getId() {
        return id;
    }

    public Filiere getFiliere() {
        return filiere;
    }

    public AnneeUniversitaire getAnnee() {
        return annee;
    }

    public long getGraine() {
        return graine;
    }

    public Utilisateur getLanceePar() {
        return lanceePar;
    }

    public Instant getLanceeLe() {
        return lanceeLe;
    }

    public long getDureeMs() {
        return dureeMs;
    }

    public Utilisateur getPublieePar() {
        return publieePar;
    }

    public Instant getPublieeLe() {
        return publieeLe;
    }

    public List<Affectation> getAffectations() {
        return List.copyOf(affectations);
    }
}
