package td.insta.pfe.profil;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/** Spécialité d'un enseignant ou d'un responsable de filière, saisie par lui-même (US-74, H-19). */
@Entity
@HorsAnnee
@Table(name = "specialite_enseignant")
public class Specialite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @Column(nullable = false, length = SpecialitesService.LONGUEUR_MAX)
    private String libelle;

    protected Specialite() {
        // requis par JPA
    }

    public Specialite(Utilisateur utilisateur, String libelle) {
        this.utilisateur = utilisateur;
        this.libelle = libelle;
    }

    public Long getId() {
        return id;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public String getLibelle() {
        return libelle;
    }
}
