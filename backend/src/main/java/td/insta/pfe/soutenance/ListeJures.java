package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Jurés autorisés d'une filière pour l'année (US-75, H-21 : choix provisoire de l'étudiant, à
 * confirmer auprès de l'INSTA). Le président, le rapporteur et l'examinateur du planning sont choisis
 * dans cette liste ; l'encadrant interne siège d'office, même s'il n'y figure pas.
 */
@Entity
@LieeAAnnee("annee")
@Table(name = "liste_jures")
public class ListeJures {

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

    @ManyToMany
    @JoinTable(name = "jure_autorise", joinColumns = @JoinColumn(name = "liste_id"),
            inverseJoinColumns = @JoinColumn(name = "utilisateur_id"))
    private Set<Utilisateur> jures = new HashSet<>();

    protected ListeJures() {
        // requis par JPA
    }

    ListeJures(Filiere filiere, AnneeUniversitaire annee, Set<Utilisateur> jures, Utilisateur auteur) {
        this.filiere = filiere;
        this.annee = annee;
        this.jures.addAll(jures);
        this.auteur = auteur;
        this.dateModification = Instant.now();
    }

    /**
     * Remplace les jurés. La date et l'auteur ne changent que si la liste change vraiment : enregistrer
     * deux fois la même liste ne signale pas le planning « à régénérer ».
     *
     * @return vrai si la liste a changé
     */
    boolean remplacer(Set<Utilisateur> nouveaux, Utilisateur auteur) {
        if (ids(nouveaux).equals(ids(jures))) {
            return false;
        }
        jures.clear();
        jures.addAll(nouveaux);
        this.auteur = auteur;
        this.dateModification = Instant.now();
        return true;
    }

    /** Vrai si un planning généré à cette date l'a été avant le dernier changement de la liste. */
    boolean modifieeApres(Instant generation) {
        return dateModification.isAfter(generation);
    }

    Set<Long> ids() {
        return ids(jures);
    }

    private static Set<Long> ids(Set<Utilisateur> personnes) {
        return personnes.stream().map(Utilisateur::getId).collect(Collectors.toSet());
    }

    public Long getId() {
        return id;
    }

    public Set<Utilisateur> getJures() {
        return jures;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDateModification() {
        return dateModification;
    }
}
