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
import td.insta.pfe.structure.Departement;
import td.insta.pfe.utilisateur.Utilisateur;

/** Informations d'un compte enseignant : grade, département et capacité d'encadrement. */
@Entity
@HorsAnnee
@Table(name = "profil_enseignant")
public class ProfilEnseignant {

    @Id
    @Column(name = "utilisateur_id")
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @Column(length = 60)
    private String grade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "departement_id", nullable = false)
    private Departement departement;

    @Column(name = "capacite_encadrement", nullable = false)
    private int capaciteEncadrement;

    protected ProfilEnseignant() {
        // requis par JPA
    }

    public ProfilEnseignant(Utilisateur utilisateur, String grade, Departement departement, int capacite) {
        this.utilisateur = utilisateur;
        appliquer(grade, departement, capacite);
    }

    public void modifier(String grade, Departement departement, int capacite) {
        appliquer(grade, departement, capacite);
    }

    private void appliquer(String grade, Departement departement, int capacite) {
        this.grade = grade == null || grade.isBlank() ? null : grade.trim();
        this.departement = departement;
        this.capaciteEncadrement = capacite;
    }

    public Long getId() {
        return id;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public String getGrade() {
        return grade;
    }

    public Departement getDepartement() {
        return departement;
    }

    public int getCapaciteEncadrement() {
        return capaciteEncadrement;
    }
}
