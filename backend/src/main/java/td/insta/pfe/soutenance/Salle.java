package td.insta.pfe.soutenance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import td.insta.pfe.annee.HorsAnnee;

/**
 * Salle où une soutenance peut avoir lieu (US-38, BF-16). La capacité est enregistrée mais
 * n'est pas une contrainte du planning (hypothèse H-04 du backlog).
 */
@Entity
@HorsAnnee
@Table(name = "salle")
public class Salle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String nom;

    @Column(nullable = false)
    private int capacite;

    @Column(length = 255)
    private String equipement;

    @Column(nullable = false)
    private boolean actif = true;

    protected Salle() {
        // requis par JPA
    }

    public Salle(String nom, int capacite, String equipement) {
        appliquer(nom, capacite, equipement);
    }

    // Pas de méthode « final » dans une entité (règle Sonar java:S8947).
    public void modifier(String nom, int capacite, String equipement) {
        appliquer(nom, capacite, equipement);
    }

    private void appliquer(String nom, int capacite, String equipement) {
        this.nom = nom.trim();
        this.capacite = capacite;
        this.equipement = equipement == null || equipement.isBlank() ? null : equipement.trim();
    }

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public int getCapacite() {
        return capacite;
    }

    public String getEquipement() {
        return equipement;
    }

    public boolean isActif() {
        return actif;
    }

    void changerActivation(boolean actif) {
        this.actif = actif;
    }
}
