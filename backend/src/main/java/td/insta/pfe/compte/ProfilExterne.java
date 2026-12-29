package td.insta.pfe.compte;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/** Informations d'un encadrant externe (US-19) : son entreprise et, s'il y a lieu, sa fonction. */
@Entity
@HorsAnnee
@Table(name = "profil_externe")
public class ProfilExterne {

    @Id
    @Column(name = "utilisateur_id")
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @Column(nullable = false, length = 150)
    private String entreprise;

    @Column(length = 100)
    private String fonction;

    protected ProfilExterne() {
        // requis par JPA
    }

    public ProfilExterne(Utilisateur utilisateur, String entreprise, String fonction) {
        this.utilisateur = utilisateur;
        appliquer(entreprise, fonction);
    }

    public void modifier(String entreprise, String fonction) {
        appliquer(entreprise, fonction);
    }

    private void appliquer(String entreprise, String fonction) {
        this.entreprise = entreprise.trim();
        this.fonction = fonction == null || fonction.isBlank() ? null : fonction.trim();
    }

    public Long getId() {
        return id;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public String getEntreprise() {
        return entreprise;
    }

    public String getFonction() {
        return fonction;
    }
}
