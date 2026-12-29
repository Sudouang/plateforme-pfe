package td.insta.pfe.soutenance;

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
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.utilisateur.Utilisateur;

/** Une personne du jury d'une soutenance et son rôle (diagramme de classes). */
@Entity
@LieeAAnnee("soutenance")
@Table(name = "membre_jury")
public class MembreJury {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "soutenance_id", nullable = false)
    private Soutenance soutenance;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoleJury role;

    protected MembreJury() {
        // requis par JPA
    }

    MembreJury(Soutenance soutenance, Utilisateur utilisateur, RoleJury role) {
        this.soutenance = soutenance;
        this.utilisateur = utilisateur;
        this.role = role;
    }

    /** Une autre personne prend ce rôle (US-76). */
    void remplacer(Utilisateur utilisateur) {
        this.utilisateur = utilisateur;
    }

    public Long getId() {
        return id;
    }

    public Soutenance getSoutenance() {
        return soutenance;
    }

    public Utilisateur getUtilisateur() {
        return utilisateur;
    }

    public RoleJury getRole() {
        return role;
    }
}
