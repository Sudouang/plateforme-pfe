package td.insta.pfe.structure;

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
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

@Entity
@HorsAnnee
@Table(name = "filiere")
public class Filiere {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String nom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Niveau niveau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "departement_id", nullable = false)
    private Departement departement;

    /** Enseignant responsable de la filière ; au plus un. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responsable_id")
    private Utilisateur responsable;

    @Column(nullable = false)
    private boolean actif = true;

    protected Filiere() {
        // requis par JPA
    }

    public Filiere(String code, String nom, Niveau niveau, Departement departement, Utilisateur responsable) {
        appliquer(code, nom, niveau, departement, responsable);
    }

    // Pas de méthode « final » dans une entité : Hibernate ne pourrait pas l'intercepter
    // sur un proxy chargé en différé (règle Sonar java:S8947).
    public void modifier(String code, String nom, Niveau niveau, Departement departement,
            Utilisateur responsable) {
        appliquer(code, nom, niveau, departement, responsable);
    }

    private void appliquer(String code, String nom, Niveau niveau, Departement departement,
            Utilisateur responsable) {
        this.code = Codes.normaliser(code);
        this.nom = nom.trim();
        this.niveau = niveau;
        this.departement = departement;
        this.responsable = responsable;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getNom() {
        return nom;
    }

    public Niveau getNiveau() {
        return niveau;
    }

    public Departement getDepartement() {
        return departement;
    }

    public Utilisateur getResponsable() {
        return responsable;
    }

    public boolean isActif() {
        return actif;
    }

    void changerActivation(boolean actif) {
        this.actif = actif;
    }
}
