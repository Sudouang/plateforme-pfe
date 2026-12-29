package td.insta.pfe.jalon;

import java.time.Instant;
import java.time.LocalDate;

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
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Échéance commune aux projets d'une filière pour une année (US-26), par exemple « Rapport
 * intermédiaire » au 15 mars. Chaque projet de la filière la suit, y compris ceux créés après coup.
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "jalon")
public class Jalon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @Column(nullable = false, length = 100)
    private String nom;

    /** Dernier jour pour rendre le livrable, inclus. */
    @Column(name = "date_limite", nullable = false)
    private LocalDate dateLimite;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modifie_par", nullable = false)
    private Utilisateur modifiePar;

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    protected Jalon() {
        // requis par JPA
    }

    public Jalon(Filiere filiere, AnneeUniversitaire annee, String nom, LocalDate dateLimite, Utilisateur auteur) {
        this.filiere = filiere;
        this.annee = annee;
        modifier(nom, dateLimite, auteur);
    }

    public void modifier(String nouveauNom, LocalDate nouvelleDate, Utilisateur auteur) {
        this.nom = nouveauNom;
        this.dateLimite = nouvelleDate;
        this.modifiePar = auteur;
        this.modifieLe = Instant.now();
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

    public String getNom() {
        return nom;
    }

    public LocalDate getDateLimite() {
        return dateLimite;
    }

    public Utilisateur getModifiePar() {
        return modifiePar;
    }

    public Instant getModifieLe() {
        return modifieLe;
    }
}
