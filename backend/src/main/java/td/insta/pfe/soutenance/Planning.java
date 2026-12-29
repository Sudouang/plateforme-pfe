package td.insta.pfe.soutenance;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import jakarta.persistence.Version;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Planning des soutenances d'une filière pour l'année (US-41) : brouillon jusqu'à sa publication. */
@Entity
@LieeAAnnee("annee")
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

    @Column(name = "penalite_equilibre")
    private Long penaliteEquilibre;

    @Column(name = "penalite_trous")
    private Long penaliteTrous;

    @Column(name = "penalite_specialite")
    private Long penaliteSpecialite;

    @Column(name = "penalite_salles")
    private Long penaliteSalles;

    @Column(name = "score_souple")
    private Long scoreSouple;

    @Column(name = "date_generation", nullable = false)
    private Instant dateGeneration = Instant.now();

    @OneToMany(mappedBy = "planning", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Soutenance> soutenances = new ArrayList<>();

    @OneToMany(mappedBy = "planning", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<SoutenanceNonPlacee> nonPlacees = new ArrayList<>();

    /** Ajustements manuels (déplacements, changements de jury), du plus ancien au plus récent. */
    @OneToMany(mappedBy = "planning", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<AjustementSoutenance> ajustements = new ArrayList<>();

    /** Date de la publication (US-45) ; {@code null} tant que le planning est un brouillon. */
    @Column(name = "publie_le")
    private Instant publieLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publie_par_id")
    private Utilisateur publiePar;

    /** Incrémentée à chaque ajustement manuel : un écran resté sur une version dépassée est refusé (US-44). */
    @Version
    private long version;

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

    /**
     * Publie le planning (US-45) : chaque soutenance placée passe à l'état PLANIFIEE ; les
     * soutenances non placées restent non planifiées. Seul un retrait (US-79) le remet au brouillon.
     */
    void publier(Utilisateur auteur) {
        // À la microseconde, comme en base : l'envoi des convocations recopie cette date (US-78).
        this.publieLe = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.publiePar = auteur;
        soutenances.forEach(Soutenance::planifier);
    }

    /**
     * Retire la publication (US-79) : le planning redevient un brouillon, avec ses soutenances, leurs
     * places, leurs jurys et ses ajustements. La date et l'auteur de la publication retirée sont
     * gardés dans {@link RetraitPublication}, à créer avant.
     */
    void retirerPublication() {
        this.publieLe = null;
        this.publiePar = null;
        soutenances.forEach(Soutenance::remettreEnBrouillon);
    }

    public boolean estPublie() {
        return publieLe != null;
    }

    public Instant getPublieLe() {
        return publieLe;
    }

    public Utilisateur getPubliePar() {
        return publiePar;
    }

    /** Contraintes souples C-07 à C-10 et leur total pondéré (US-42). */
    void noter(ScoreSouple.Penalites penalites, long total) {
        this.penaliteEquilibre = penalites.equilibre();
        this.penaliteTrous = penalites.trous();
        this.penaliteSpecialite = penalites.specialite();
        this.penaliteSalles = penalites.salles();
        this.scoreSouple = total;
    }

    /** Durée de toute la génération : lecture, calcul et enregistrement (US-42). */
    void terminer(long dureeMs) {
        this.dureeMs = dureeMs;
    }

    /** Les pénalités souples, ou {@code null} pour un planning généré avant l'US-42. */
    public ScoreSouple.Penalites getPenalites() {
        return scoreSouple == null ? null
                : new ScoreSouple.Penalites(penaliteEquilibre, penaliteTrous, penaliteSpecialite, penaliteSalles);
    }

    public Long getScoreSouple() {
        return scoreSouple;
    }

    void ajouter(Soutenance soutenance) {
        soutenances.add(soutenance);
    }

    void ajouter(SoutenanceNonPlacee nonPlacee) {
        nonPlacees.add(nonPlacee);
    }

    void ajouter(AjustementSoutenance ajustement) {
        ajustements.add(ajustement);
    }

    public List<AjustementSoutenance> getAjustements() {
        return ajustements;
    }

    public long getVersion() {
        return version;
    }

    public AnneeUniversitaire getAnnee() {
        return annee;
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
