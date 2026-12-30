package td.insta.pfe.binome;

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
 * Étudiant seul ou binôme qui réalise un PFE pendant une année (BF-06). Le groupe naît avec son
 * premier membre ; un second le rejoint en acceptant une invitation (US-21).
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "groupe")
public class Groupe {

    /** Un PFE se fait seul ou à deux. */
    public static final int TAILLE_MAX = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @OneToMany(mappedBy = "groupe", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dateEntree, id")
    private List<MembreGroupe> membres = new ArrayList<>();

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation = Instant.now();

    protected Groupe() {
        // requis par JPA
    }

    public Groupe(AnneeUniversitaire annee, Filiere filiere, Utilisateur fondateur) {
        this.annee = annee;
        this.filiere = filiere;
        membres.add(new MembreGroupe(this, fondateur));
    }

    /** US-80 : le groupe qui reprend un projet, formé d'emblée avec tous ceux qui reviennent. */
    public static Groupe repris(AnneeUniversitaire annee, Filiere filiere, List<Utilisateur> etudiants) {
        Groupe g = new Groupe(annee, filiere, etudiants.getFirst());
        etudiants.stream().skip(1).forEach(g::accueillir);
        return g;
    }

    /** Un camarade rejoint le groupe (acceptation d'une invitation, US-21). */
    void accueillir(Utilisateur etudiant) {
        if (estComplet()) {
            throw new IllegalStateException("Le groupe est déjà complet.");
        }
        membres.add(new MembreGroupe(this, etudiant));
    }

    public boolean estComplet() {
        return membres.size() >= TAILLE_MAX;
    }

    public Long getId() {
        return id;
    }

    public AnneeUniversitaire getAnnee() {
        return annee;
    }

    public Filiere getFiliere() {
        return filiere;
    }

    public List<MembreGroupe> getMembres() {
        return List.copyOf(membres);
    }

    public Instant getDateCreation() {
        return dateCreation;
    }
}
