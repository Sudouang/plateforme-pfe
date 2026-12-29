package td.insta.pfe.soutenance;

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
import jakarta.persistence.Table;
import td.insta.pfe.annee.LieeAAnnee;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Trace d'un ajustement manuel d'un planning brouillon : qui a changé quelle soutenance, quoi et
 * quand. Un déplacement (US-44) garde l'ancienne et la nouvelle place ; un remplacement de juré
 * (US-76) garde le rôle, le membre sortant et le membre entrant ; un échange de rôles (US-76) garde
 * les deux personnes et les deux rôles. Elle part avec son planning.
 */
@Entity
@LieeAAnnee("planning")
@Table(name = "ajustement_soutenance")
public class AjustementSoutenance {

    /** Ce qui a été changé à la main. La base prévoit aussi le placement de l'US-77. */
    public enum Type {
        DEPLACEMENT,
        PLACEMENT,
        REMPLACEMENT_JURE,
        ECHANGE_ROLES
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planning_id", nullable = false)
    private Planning planning;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "projet_id", nullable = false)
    private Projet projet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ancien_creneau_id")
    private Creneau ancienCreneau;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ancienne_salle_id")
    private Salle ancienneSalle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nouveau_creneau_id")
    private Creneau nouveauCreneau;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nouvelle_salle_id")
    private Salle nouvelleSalle;

    /** Le rôle changé : celui que quitte {@link #ancienJure} et que prend {@link #nouveauJure}. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RoleJury role;

    /** Pour un échange : le rôle que tenait {@link #nouveauJure} et que prend {@link #ancienJure}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "role_echange", length = 20)
    private RoleJury roleEchange;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ancien_jure_id")
    private Utilisateur ancienJure;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nouveau_jure_id")
    private Utilisateur nouveauJure;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "date_ajustement", nullable = false)
    private Instant date = Instant.now();

    protected AjustementSoutenance() {
        // requis par JPA
    }

    private AjustementSoutenance(Planning planning, Soutenance soutenance, Type type, Utilisateur auteur) {
        this.planning = planning;
        this.projet = soutenance.getProjet();
        this.type = type;
        this.auteur = auteur;
    }

    /** La soutenance passe à une autre place, jury conservé (US-44). */
    static AjustementSoutenance deplacement(Planning planning, Soutenance avant, Creneau creneau, Salle salle,
            Utilisateur auteur) {
        AjustementSoutenance a = new AjustementSoutenance(planning, avant, Type.DEPLACEMENT, auteur);
        a.ancienCreneau = avant.getCreneau();
        a.ancienneSalle = avant.getSalle();
        a.nouveauCreneau = creneau;
        a.nouvelleSalle = salle;
        return a;
    }

    /** Une soutenance non placée est placée à la main (US-77) : sa place ; son jury est dans membre_jury. */
    static AjustementSoutenance placement(Planning planning, Soutenance placee, Utilisateur auteur) {
        AjustementSoutenance a = new AjustementSoutenance(planning, placee, Type.PLACEMENT, auteur);
        a.nouveauCreneau = placee.getCreneau();
        a.nouvelleSalle = placee.getSalle();
        return a;
    }

    /** {@code nouveau} prend le rôle que tenait {@code ancien}, qui quitte le jury (US-76). */
    static AjustementSoutenance remplacement(Planning planning, Soutenance soutenance, RoleJury role,
            Utilisateur ancien, Utilisateur nouveau, Utilisateur auteur) {
        AjustementSoutenance a = new AjustementSoutenance(planning, soutenance, Type.REMPLACEMENT_JURE, auteur);
        a.role = role;
        a.ancienJure = ancien;
        a.nouveauJure = nouveau;
        return a;
    }

    /**
     * {@code nouveau} prend {@code role}, que tenait {@code ancien}, et {@code ancien} prend
     * {@code roleEchange}, que tenait {@code nouveau} (US-76).
     */
    static AjustementSoutenance echange(Planning planning, Soutenance soutenance, RoleJury role, Utilisateur ancien,
            RoleJury roleEchange, Utilisateur nouveau, Utilisateur auteur) {
        AjustementSoutenance a = new AjustementSoutenance(planning, soutenance, Type.ECHANGE_ROLES, auteur);
        a.role = role;
        a.roleEchange = roleEchange;
        a.ancienJure = ancien;
        a.nouveauJure = nouveau;
        return a;
    }

    public Projet getProjet() {
        return projet;
    }

    public Type getType() {
        return type;
    }

    public Creneau getAncienCreneau() {
        return ancienCreneau;
    }

    public Salle getAncienneSalle() {
        return ancienneSalle;
    }

    public Creneau getNouveauCreneau() {
        return nouveauCreneau;
    }

    public Salle getNouvelleSalle() {
        return nouvelleSalle;
    }

    public RoleJury getRole() {
        return role;
    }

    public RoleJury getRoleEchange() {
        return roleEchange;
    }

    public Utilisateur getAncienJure() {
        return ancienJure;
    }

    public Utilisateur getNouveauJure() {
        return nouveauJure;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public Instant getDate() {
        return date;
    }
}
