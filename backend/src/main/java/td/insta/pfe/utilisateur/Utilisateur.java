package td.insta.pfe.utilisateur;

import java.time.Instant;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import td.insta.pfe.annee.HorsAnnee;

/** Compte d'une personne qui se connecte à la plateforme. */
@Entity
@HorsAnnee
@Table(name = "utilisateur")
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(nullable = false, unique = true)
    private String email;

    /** Empreinte BCrypt du mot de passe. */
    @Column(name = "mot_de_passe", nullable = false, length = 100)
    private String motDePasse;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Role role;

    @Column(nullable = false)
    private boolean actif = true;

    /** US-33 : recevoir aussi par e-mail les avis secondaires ; les importants partent toujours. */
    @Column(name = "courriels_secondaires", nullable = false)
    private boolean courrielsSecondaires = true;

    @Column(name = "date_creation", nullable = false, updatable = false)
    private Instant dateCreation = Instant.now();

    /** Dernière connexion réussie (US-37) ; null tant que le compte ne s'est jamais connecté. */
    @Column(name = "derniere_connexion")
    private Instant derniereConnexion;

    protected Utilisateur() {
        // requis par JPA
    }

    public Utilisateur(String nom, String prenom, String email, String motDePasse, Role role) {
        this.nom = nom.trim();
        this.prenom = prenom.trim();
        this.email = normaliserEmail(email);
        this.motDePasse = motDePasse;
        this.role = role;
    }

    /** Les adresses sont comparées sans tenir compte de la casse ni des espaces autour. */
    public static String normaliserEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public String getEmail() {
        return email;
    }

    public String getMotDePasse() {
        return motDePasse;
    }

    public void modifierIdentite(String nom, String prenom, String email) {
        this.nom = nom.trim();
        this.prenom = prenom.trim();
        this.email = normaliserEmail(email);
    }

    public void changerMotDePasse(String nouvelleEmpreinte) {
        this.motDePasse = nouvelleEmpreinte;
    }

    public Role getRole() {
        return role;
    }

    public void changerRole(Role role) {
        this.role = role;
    }

    public boolean isActif() {
        return actif;
    }

    public void desactiver() {
        this.actif = false;
    }

    public void activer() {
        this.actif = true;
    }

    public Instant getDerniereConnexion() {
        return derniereConnexion;
    }

    /** Note une connexion réussie (US-37). */
    public void noterConnexion() {
        this.derniereConnexion = Instant.now();
    }

    public boolean isCourrielsSecondaires() {
        return courrielsSecondaires;
    }

    public void choisirCourrielsSecondaires(boolean recevoir) {
        this.courrielsSecondaires = recevoir;
    }

    public Instant getDateCreation() {
        return dateCreation;
    }
}
