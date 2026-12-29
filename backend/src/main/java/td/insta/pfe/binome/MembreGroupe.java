package td.insta.pfe.binome;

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
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Appartenance d'un étudiant à un groupe. L'année y est recopiée pour que la base garantisse
 * qu'un étudiant n'a qu'un seul groupe par année.
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "membre_groupe")
public class MembreGroupe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "groupe_id", nullable = false)
    private Groupe groupe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "etudiant_id", nullable = false)
    private Utilisateur etudiant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Column(name = "date_entree", nullable = false)
    private Instant dateEntree = Instant.now();

    protected MembreGroupe() {
        // requis par JPA
    }

    MembreGroupe(Groupe groupe, Utilisateur etudiant) {
        this.groupe = groupe;
        this.etudiant = etudiant;
        this.annee = groupe.getAnnee();
    }

    public Long getId() {
        return id;
    }

    public Groupe getGroupe() {
        return groupe;
    }

    public Utilisateur getEtudiant() {
        return etudiant;
    }

    public Instant getDateEntree() {
        return dateEntree;
    }
}
