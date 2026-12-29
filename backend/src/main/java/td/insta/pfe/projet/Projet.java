package td.insta.pfe.projet;

import java.time.Instant;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Projet de fin d'études d'un groupe (US-24) : un sujet, encadré par son auteur. Né de la
 * publication de l'affectation ; un ajustement ultérieur peut changer son sujet.
 */
@Entity
@LieeAAnnee("groupe")
@Table(name = "projet")
public class Projet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "groupe_id", nullable = false, unique = true)
    private Groupe groupe;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sujet_id", nullable = false, unique = true)
    private Sujet sujet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "encadrant_id", nullable = false)
    private Utilisateur encadrant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EtatProjet etat = EtatProjet.EN_COURS;

    @Column(name = "date_affectation", nullable = false)
    private Instant dateAffectation;

    protected Projet() {
        // requis par JPA
    }

    public Projet(Groupe groupe, Sujet sujet) {
        this.groupe = groupe;
        changerSujet(sujet);
    }

    /** Nouveau sujet, donc nouvel encadrant : son auteur. */
    public void changerSujet(Sujet nouveau) {
        this.sujet = nouveau;
        this.encadrant = nouveau.getAuteur();
        this.dateAffectation = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Groupe getGroupe() {
        return groupe;
    }

    public Sujet getSujet() {
        return sujet;
    }

    public Utilisateur getEncadrant() {
        return encadrant;
    }

    public EtatProjet getEtat() {
        return etat;
    }

    public Instant getDateAffectation() {
        return dateAffectation;
    }
}
