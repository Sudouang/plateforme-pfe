package td.insta.pfe.compte;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Informations d'un compte étudiant : matricule et filière d'inscription. */
@Entity
@HorsAnnee
@Table(name = "profil_etudiant")
public class ProfilEtudiant {

    @Id
    @Column(name = "utilisateur_id")
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @Column(nullable = false, unique = true, length = 30)
    private String matricule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    protected ProfilEtudiant() {
        // requis par JPA
    }

    public ProfilEtudiant(Utilisateur utilisateur, String matricule, Filiere filiere) {
        this.utilisateur = utilisateur;
        appliquer(matricule, filiere);
    }

    public void modifier(String matricule, Filiere filiere) {
        appliquer(matricule, filiere);
    }

    private void appliquer(String matricule, Filiere filiere) {
        this.matricule = normaliserMatricule(matricule);
        this.filiere = filiere;
    }

    static String normaliserMatricule(String matricule) {
        return matricule.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public Long getId() {
        return id;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public String getMatricule() {
        return matricule;
    }

    public Filiere getFiliere() {
        return filiere;
    }
}
