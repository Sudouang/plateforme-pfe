package td.insta.pfe.sujet;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Un sujet de PFE proposé par un enseignant (US-14, BF-01), puis soumis au responsable de
 * filière qui le valide ou le refuse (US-16, BF-03).
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "sujet")
public class Sujet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String titre;

    @Column(nullable = false, length = 5000)
    private String description;

    @Column(nullable = false, length = 3000)
    private String objectifs;

    @Column(length = 2000)
    private String prerequis;

    @Column(nullable = false, length = 100)
    private String domaine;

    @Column(name = "nb_etudiants", nullable = false)
    private int nbEtudiants;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutSujet statut = StatutSujet.BROUILLON;

    @Column(name = "motif_refus", length = 1000)
    private String motifRefus;

    /** Entreprise qui propose le sujet (US-19) ; null pour un sujet de l'INSTA. */
    @Column(length = 150)
    private String entreprise;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false, updatable = false)
    private Utilisateur auteur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false, updatable = false)
    private AnneeUniversitaire annee;

    @ManyToMany
    @JoinTable(name = "sujet_filiere",
            joinColumns = @JoinColumn(name = "sujet_id"),
            inverseJoinColumns = @JoinColumn(name = "filiere_id"))
    private Set<Filiere> filieres = new LinkedHashSet<>();

    @ElementCollection
    @CollectionTable(name = "sujet_technologie", joinColumns = @JoinColumn(name = "sujet_id"))
    @OrderColumn(name = "rang")
    @Column(name = "technologie", nullable = false, length = 40)
    private List<String> technologies = new ArrayList<>();

    @Column(name = "date_creation", nullable = false, updatable = false)
    private Instant dateCreation = Instant.now();

    @Column(name = "date_modification", nullable = false)
    private Instant dateModification = dateCreation;

    @Column(name = "date_soumission")
    private Instant dateSoumission;

    /** Responsable qui a validé ou refusé le sujet en dernier. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decideur_id")
    private Utilisateur decideur;

    @Column(name = "date_decision")
    private Instant dateDecision;

    /** Verrouillage optimiste : deux décisions simultanées ne peuvent pas aboutir toutes les deux. */
    @Version
    private long version;

    protected Sujet() {
        // requis par JPA
    }

    /** Un nouveau sujet est toujours un brouillon de l'année donnée. */
    public Sujet(Utilisateur auteur, AnneeUniversitaire annee, Contenu contenu) {
        this.auteur = auteur;
        this.annee = annee;
        appliquer(contenu);
    }

    /**
     * US-80 : la copie du sujet d'un projet repris, dans l'année active. Déjà affectée, elle n'entre ni au
     * catalogue ni dans les vœux et ne se modifie pas. Son auteur est l'encadrant du projet repris.
     */
    public static Sujet copiePourReprise(Sujet origine, Utilisateur encadrant, AnneeUniversitaire annee,
            Filiere filiere, int nbEtudiants) {
        return anterieur(encadrant, annee, new Contenu(origine.getTitre(), origine.getDescription(),
                origine.getObjectifs(), origine.getPrerequis(), origine.getDomaine(), nbEtudiants, List.of(filiere),
                origine.getTechnologies()), origine.getEntreprise());
    }

    /** US-80 : le sujet d'un projet commencé une année passée, déjà affecté lui aussi. */
    public static Sujet anterieur(Utilisateur encadrant, AnneeUniversitaire annee, Contenu contenu,
            String entreprise) {
        Sujet sujet = new Sujet(encadrant, annee, contenu);
        sujet.entreprise = entreprise;
        sujet.statut = StatutSujet.AFFECTE;
        return sujet;
    }

    /** Ce que l'enseignant saisit : regroupé pour ne pas multiplier les paramètres. */
    public record Contenu(String titre, String description, String objectifs, String prerequis,
            String domaine, int nbEtudiants, Collection<Filiere> filieres, List<String> technologies) {
    }

    /**
     * Rattache le sujet à l'entreprise de son auteur externe (US-19), relue à chaque
     * enregistrement par l'auteur : une correction du nom par l'administrateur s'y reporte.
     */
    public void rattacherEntreprise(String entreprise) {
        this.entreprise = entreprise;
    }

    /** Un brouillon ou un sujet refusé peut encore être modifié ou retiré par son auteur (US-15). */
    public boolean isModifiable() {
        return statut == StatutSujet.BROUILLON || statut == StatutSujet.REFUSE;
    }

    /**
     * Corrige le contenu (US-15). Un sujet refusé redevient un brouillon ; le motif du refus
     * reste visible pour guider la correction.
     */
    public void modifier(Contenu contenu) {
        if (!isModifiable()) {
            throw new IllegalStateException("Sujet non modifiable à l'état " + statut);
        }
        appliquer(contenu);
        statut = StatutSujet.BROUILLON;
    }

    /** Envoie le brouillon au responsable de filière (US-16). */
    public void soumettre() {
        exiger(StatutSujet.BROUILLON);
        statut = StatutSujet.SOUMIS;
        dateSoumission = Instant.now();
    }

    /** Le sujet entre au catalogue ; un ancien motif de refus n'a plus lieu d'être. */
    public void valider(Utilisateur responsable) {
        exiger(StatutSujet.SOUMIS);
        statut = StatutSujet.VALIDE;
        motifRefus = null;
        decider(responsable);
    }

    /** Le sujet retourne à son auteur avec le motif, pour correction (US-15). */
    public void refuser(Utilisateur responsable, String motif) {
        exiger(StatutSujet.SOUMIS);
        if (motif == null || motif.isBlank()) {
            throw new IllegalArgumentException("Le motif du refus est obligatoire");
        }
        statut = StatutSujet.REFUSE;
        motifRefus = motif;
        decider(responsable);
    }

    private void decider(Utilisateur responsable) {
        this.decideur = responsable;
        this.dateDecision = Instant.now();
    }

    private void exiger(StatutSujet attendu) {
        if (statut != attendu) {
            throw new IllegalStateException("Sujet à l'état " + statut + " au lieu de " + attendu);
        }
    }

    // Pas de méthode « final » dans une entité (règle Sonar java:S8947).
    private void appliquer(Contenu c) {
        this.titre = c.titre();
        this.description = c.description();
        this.objectifs = c.objectifs();
        this.prerequis = c.prerequis();
        this.domaine = c.domaine();
        this.nbEtudiants = c.nbEtudiants();
        this.filieres.clear();
        this.filieres.addAll(c.filieres());
        this.technologies.clear();
        this.technologies.addAll(c.technologies());
        this.dateModification = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getTitre() {
        return titre;
    }

    public String getDescription() {
        return description;
    }

    public String getObjectifs() {
        return objectifs;
    }

    public String getPrerequis() {
        return prerequis;
    }

    public String getDomaine() {
        return domaine;
    }

    public String getEntreprise() {
        return entreprise;
    }

    public int getNbEtudiants() {
        return nbEtudiants;
    }

    public StatutSujet getStatut() {
        return statut;
    }

    public String getMotifRefus() {
        return motifRefus;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public AnneeUniversitaire getAnnee() {
        return annee;
    }

    public Set<Filiere> getFilieres() {
        return Set.copyOf(filieres);
    }

    public List<String> getTechnologies() {
        return List.copyOf(technologies);
    }

    public Instant getDateCreation() {
        return dateCreation;
    }

    public Instant getDateModification() {
        return dateModification;
    }

    public Instant getDateSoumission() {
        return dateSoumission;
    }

    public Utilisateur getDecideur() {
        return decideur;
    }

    public Instant getDateDecision() {
        return dateDecision;
    }
}
