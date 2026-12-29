package td.insta.pfe.structure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import td.insta.pfe.annee.HorsAnnee;

@Entity
@HorsAnnee
@Table(name = "departement")
public class Departement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String nom;

    @Column(nullable = false)
    private boolean actif = true;

    protected Departement() {
        // requis par JPA
    }

    public Departement(String code, String nom) {
        appliquer(code, nom);
    }

    // Pas de méthode « final » dans une entité : Hibernate ne pourrait pas l'intercepter
    // sur un proxy chargé en différé (règle Sonar java:S8947).
    public void modifier(String code, String nom) {
        appliquer(code, nom);
    }

    private void appliquer(String code, String nom) {
        this.code = Codes.normaliser(code);
        this.nom = nom.trim();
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

    public boolean isActif() {
        return actif;
    }

    void changerActivation(boolean actif) {
        this.actif = actif;
    }
}
