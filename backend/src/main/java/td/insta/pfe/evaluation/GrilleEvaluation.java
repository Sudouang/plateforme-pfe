package td.insta.pfe.evaluation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Grille d'évaluation des soutenances d'une filière pour une année (US-49, H-31 : à confirmer auprès
 * de l'INSTA). Les règles (somme de 100, libellés uniques) sont vérifiées par
 * {@link GrilleEvaluationService}.
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "grille_evaluation")
public class GrilleEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filiere_id", nullable = false)
    private Filiere filiere;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "annee_id", nullable = false)
    private AnneeUniversitaire annee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_modification", nullable = false)
    private Instant dateModification;

    @Version
    private long version;

    @OneToMany(mappedBy = "grille", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Critere> criteres = new ArrayList<>();

    protected GrilleEvaluation() {
        // requis par JPA
    }

    public GrilleEvaluation(Filiere filiere, AnneeUniversitaire annee, Utilisateur auteur, List<LigneGrille> lignes) {
        this.filiere = filiere;
        this.annee = annee;
        this.auteur = auteur;
        this.dateModification = Instant.now();
        for (LigneGrille ligne : lignes) {
            criteres.add(new Critere(this, ligne, criteres.size() + 1));
        }
    }

    /** Première étape d'une modification : écrite seule, elle fait avancer la version de la grille. */
    void signer(Utilisateur auteur) {
        this.auteur = auteur;
        this.dateModification = Instant.now();
    }

    /** Deuxième étape : retire les critères absents des lignes et libère les libellés qui changent. */
    void retirerAbsents(List<LigneGrille> lignes) {
        Map<Long, LigneGrille> gardees = lignes.stream().filter(l -> l.id() != null)
                .collect(Collectors.toMap(LigneGrille::id, Function.identity()));
        criteres.removeIf(c -> !gardees.containsKey(c.getId()));
        criteres.stream()
                .filter(c -> !c.getLibelleNormalise().equals(Critere.normaliser(gardees.get(c.getId()).libelle())))
                .forEach(Critere::libererLibelle);
    }

    /** Dernière étape : met à jour les critères gardés, avec leur identifiant, et crée les nouveaux. */
    void appliquer(List<LigneGrille> lignes) {
        Map<Long, Critere> gardes = criteres.stream().collect(Collectors.toMap(Critere::getId, Function.identity()));
        int ordre = 0;
        for (LigneGrille ligne : lignes) {
            ordre++;
            if (ligne.id() == null) {
                criteres.add(new Critere(this, ligne, ordre));
            } else {
                gardes.get(ligne.id()).modifier(ligne, ordre);
            }
        }
    }

    /** Vrai si chaque identifiant envoyé désigne un critère de cette grille, une seule fois. */
    boolean reconnait(List<LigneGrille> lignes) {
        List<Long> envoyes = lignes.stream().map(LigneGrille::id).filter(Objects::nonNull).toList();
        Set<Long> siens = criteres.stream().map(Critere::getId).collect(Collectors.toSet());
        return siens.containsAll(envoyes) && envoyes.stream().distinct().count() == envoyes.size();
    }

    public Long getId() {
        return id;
    }

    public Filiere getFiliere() {
        return filiere;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDateModification() {
        return dateModification;
    }

    public long getVersion() {
        return version;
    }

    /** Les critères, dans l'ordre choisi par le responsable. */
    public List<Critere> getCriteres() {
        return criteres.stream().sorted(Comparator.comparingInt(Critere::getOrdre)).toList();
    }
}
