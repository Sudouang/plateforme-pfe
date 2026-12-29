package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Envoi des convocations d'un planning publié (US-78) : un par publication. Le planning n'est
 * gardé que par son identifiant, qui devient vide s'il est supprimé ; la filière, l'année et la date
 * de publication permettent alors encore de savoir qui a été convoqué (US-79).
 *
 * <p>US-79 : un envoi de nature {@link NatureEnvoi#RETRAIT} prévient de l'annulation les personnes
 * notifiées d'une convocation de la publication retirée. Il garde ses propres lignes : ni sa reprise
 * ni ses messages ne relisent le planning, qui a pu changer ou disparaître depuis.
 */
@Entity
@LieeAAnnee("anneeId")
@Table(name = "envoi_convocations")
public class EnvoiConvocations {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planning_id")
    private Long planningId;

    @Column(name = "filiere_id", nullable = false)
    private Long filiereId;

    @Column(name = "annee_id", nullable = false)
    private Long anneeId;

    @Column(name = "publication_du", nullable = false)
    private Instant publicationDu;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NatureEnvoi nature = NatureEnvoi.CONVOCATION;

    @Column(name = "envoye_le", nullable = false)
    private Instant envoyeLe = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "envoye_par_id", nullable = false)
    private Utilisateur envoyePar;

    @OneToMany(mappedBy = "envoi", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Convocation> convocations = new ArrayList<>();

    protected EnvoiConvocations() {
        // requis par JPA
    }

    EnvoiConvocations(Planning planning, Utilisateur auteur) {
        this(planning, auteur, NatureEnvoi.CONVOCATION);
    }

    /** Un envoi pour la publication en cours du planning, avant qu'elle soit retirée (US-79). */
    EnvoiConvocations(Planning planning, Utilisateur auteur, NatureEnvoi nature) {
        this.planningId = planning.getId();
        this.filiereId = planning.getFiliere().getId();
        this.anneeId = planning.getAnnee().getId();
        this.publicationDu = planning.getPublieLe();
        this.envoyePar = auteur;
        this.nature = nature;
    }

    Convocation ajouter(Utilisateur destinataire, TypeConvocation type) {
        Convocation c = new Convocation(this, destinataire, type);
        convocations.add(c);
        return c;
    }

    public Long getId() {
        return id;
    }

    public Long getPlanningId() {
        return planningId;
    }

    public Long getFiliereId() {
        return filiereId;
    }

    public Long getAnneeId() {
        return anneeId;
    }

    public Instant getPublicationDu() {
        return publicationDu;
    }

    public NatureEnvoi getNature() {
        return nature;
    }

    public Instant getEnvoyeLe() {
        return envoyeLe;
    }

    public Utilisateur getEnvoyePar() {
        return envoyePar;
    }

    public List<Convocation> getConvocations() {
        return convocations;
    }
}
