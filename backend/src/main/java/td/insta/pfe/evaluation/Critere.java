package td.insta.pfe.evaluation;

import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.commun.Textes;

/**
 * Un critère de la grille d'évaluation (US-49) et sa part dans la note, en pourcentage entier. Il garde
 * son identifiant quand la grille est modifiée : les notes du jury (US-50) y sont rattachées.
 */
@Entity
@LieeAAnnee("grille")
@Table(name = "critere")
public class Critere {

    public static final int LONGUEUR_LIBELLE = 100;

    private static final char INSECABLE = '\u00A0';
    private static final char INSECABLE_FINE = '\u202F';

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grille_id", nullable = false)
    private GrilleEvaluation grille;

    @Column(nullable = false, length = LONGUEUR_LIBELLE)
    private String libelle;

    /** Le libellé comparable, unique dans la grille. */
    @Column(name = "libelle_normalise", nullable = false, length = 300)
    private String libelleNormalise;

    @Column(nullable = false)
    private int ponderation;

    @Column(nullable = false)
    private int ordre;

    protected Critere() {
        // requis par JPA
    }

    Critere(GrilleEvaluation grille, LigneGrille ligne, int ordre) {
        this.grille = grille;
        appliquer(ligne, ordre);
    }

    void modifier(LigneGrille ligne, int ordre) {
        appliquer(ligne, ordre);
    }

    private void appliquer(LigneGrille ligne, int ordre) {
        this.libelle = ligne.libelle();
        this.libelleNormalise = normaliser(ligne.libelle());
        this.ponderation = ligne.ponderation();
        this.ordre = ordre;
    }

    /**
     * Rend son libellé à la grille avant une modification, pour que deux critères puissent échanger
     * les leurs sans se heurter à l'unicité. Un vrai libellé ne commence jamais par une espace.
     */
    void libererLibelle() {
        this.libelleNormalise = " " + id;
    }

    /** Le libellé sans espaces en trop, insécables comprises. */
    static String propre(String libelle) {
        return libelle == null ? "" : Textes.espaces(libelle.replace(INSECABLE, ' ').replace(INSECABLE_FINE, ' '));
    }

    /** Deux libellés qui ne diffèrent que par les majuscules ou les espaces sont les mêmes. */
    static String normaliser(String libelle) {
        return propre(libelle).toLowerCase(Locale.ROOT);
    }

    public Long getId() {
        return id;
    }

    public String getLibelle() {
        return libelle;
    }

    public String getLibelleNormalise() {
        return libelleNormalise;
    }

    public int getPonderation() {
        return ponderation;
    }

    public int getOrdre() {
        return ordre;
    }
}
