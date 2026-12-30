package td.insta.pfe.projet;

import java.time.Instant;
import java.time.LocalDate;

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
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Projet de fin d'études d'un groupe (US-24) : un sujet, encadré par son auteur. Né de la
 * publication de l'affectation ; un ajustement ultérieur peut changer son sujet. Il peut aussi être la
 * reprise d'un projet non soutenu d'une année passée (US-80) : il garde alors un lien vers lui.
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

    /** US-80 : le projet non soutenu dont celui-ci est la suite. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projet_origine_id", updatable = false)
    private Projet origine;

    /** US-80 : l'année du projet d'origine, « 2025-2026 » ; null si ce projet n'est pas repris. */
    @Column(name = "annee_origine", length = 9, updatable = false)
    private String anneeOrigine;

    @Column(name = "repris_le", updatable = false)
    private Instant reprisLe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "repris_par_id", updatable = false)
    private Utilisateur reprisPar;

    protected Projet() {
        // requis par JPA
    }

    public Projet(Groupe groupe, Sujet sujet) {
        this.groupe = groupe;
        changerSujet(sujet);
    }

    /** US-80 : la suite d'un projet non soutenu, pour ce groupe de l'année active et cette copie du sujet. */
    public static Projet reprendre(Projet origine, Groupe groupe, Sujet copie, Utilisateur auteur, Instant date) {
        Projet p = anterieur(origine.getGroupe().getAnnee().getLibelle(), groupe, copie, auteur, date);
        p.origine = origine;
        return p;
    }

    /** US-80 : un projet commencé avant la plateforme : seule son année d'origine est connue. */
    public static Projet anterieur(String anneeOrigine, Groupe groupe, Sujet sujet, Utilisateur auteur,
            Instant date) {
        Projet p = new Projet(groupe, sujet);
        p.anneeOrigine = anneeOrigine;
        p.reprisLe = date;
        p.reprisPar = auteur;
        return p;
    }

    public boolean estRepris() {
        return reprisLe != null;
    }

    /** Le jour de la reprise à N'Djamena, ou null. */
    public LocalDate jourDeReprise() {
        return reprisLe == null ? null : LocalDate.ofInstant(reprisLe, Fuseau.TCHAD);
    }

    /** Ce jalon est-il demandé à ce projet ? Non si sa date limite était passée avant la reprise (US-80). */
    public boolean doitRespecter(LocalDate dateLimite) {
        return attendu(dateLimite, jourDeReprise());
    }

    /** La même règle, à partir du jour de la reprise (null si le projet n'est pas repris). */
    public static boolean attendu(LocalDate dateLimite, LocalDate jourDeReprise) {
        return jourDeReprise == null || !dateLimite.isBefore(jourDeReprise);
    }

    /** US-80 : le premier auteur du sujet, si l'encadrant a changé au fil des reprises ; sinon null. */
    public Utilisateur auteurOrigine() {
        Projet premier = this;
        while (premier.getOrigine() != null) {
            premier = premier.getOrigine();
        }
        Utilisateur auteur = premier.getSujet().getAuteur();
        return auteur.getId().equals(encadrant.getId()) ? null : auteur;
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

    public Projet getOrigine() {
        return origine;
    }

    public String getAnneeOrigine() {
        return anneeOrigine;
    }

    public Instant getReprisLe() {
        return reprisLe;
    }

    public Utilisateur getReprisPar() {
        return reprisPar;
    }
}
