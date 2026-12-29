package td.insta.pfe.voeu;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Vœux d'un groupe, du préféré au moins désiré (US-22). Commune aux deux membres d'un binôme :
 * la version refuse l'enregistrement de celui qui n'a pas vu la dernière modification de l'autre.
 */
@Entity
@LieeAAnnee("groupe")
@Table(name = "liste_voeux")
public class ListeVoeux {

    /** Un groupe classe au plus cinq sujets (BF-07). */
    public static final int MAX = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "groupe_id", nullable = false, unique = true)
    private Groupe groupe;

    @Version
    private long version;

    @OneToMany(mappedBy = "liste", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("rang")
    private List<Voeu> voeux = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modifie_par", nullable = false)
    private Utilisateur modifiePar;

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    protected ListeVoeux() {
        // requis par JPA
    }

    public ListeVoeux(Groupe groupe, Utilisateur auteur) {
        this.groupe = groupe;
        this.modifiePar = auteur;
        this.modifieLe = Instant.now();
    }

    /** Retire tous les vœux ; la base les supprime au prochain flush, avant que d'autres prennent leurs rangs. */
    void vider(Utilisateur auteur) {
        voeux.clear();
        modifiePar = auteur;
        modifieLe = Instant.now();
    }

    /** Ajoute les sujets dans l'ordre de préférence ; la liste doit avoir été vidée et enregistrée. */
    void classer(List<Sujet> sujets) {
        if (!voeux.isEmpty() || sujets.size() > MAX) {
            throw new IllegalStateException("Liste non vide ou trop longue");
        }
        for (int i = 0; i < sujets.size(); i++) {
            voeux.add(new Voeu(this, sujets.get(i), i + 1));
        }
    }

    public Long getId() {
        return id;
    }

    public Groupe getGroupe() {
        return groupe;
    }

    public long getVersion() {
        return version;
    }

    public List<Voeu> getVoeux() {
        return List.copyOf(voeux);
    }

    public Utilisateur getModifiePar() {
        return modifiePar;
    }

    public Instant getModifieLe() {
        return modifieLe;
    }
}
