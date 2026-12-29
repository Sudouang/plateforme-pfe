package td.insta.pfe.reunion;

import java.time.Instant;
import java.time.LocalDate;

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
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Tâche décidée pendant une réunion (US-30), avec une échéance facultative. Un membre du groupe ou
 * l'encadrant la marque faite ; l'auteur et la date sont notés.
 */
@Entity
@LieeAAnnee("reunion")
@Table(name = "tache_reunion")
public class TacheReunion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reunion_id", nullable = false)
    private Reunion reunion;

    @Column(nullable = false)
    private int ordre;

    @Column(nullable = false, length = 300)
    private String libelle;

    private LocalDate echeance;

    @Column(nullable = false)
    private boolean faite;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "faite_par")
    private Utilisateur faitePar;

    @Column(name = "faite_le")
    private Instant faiteLe;

    protected TacheReunion() {
        // requis par JPA
    }

    TacheReunion(Reunion reunion, int ordre, String libelle, LocalDate echeance) {
        this.reunion = reunion;
        this.ordre = ordre;
        this.libelle = libelle;
        this.echeance = echeance;
    }

    /** Correction du libellé, de l'échéance ou de la place ; l'état « faite » est gardé. */
    void corriger(int nouvelOrdre, String nouveauLibelle, LocalDate nouvelleEcheance) {
        this.ordre = nouvelOrdre;
        this.libelle = nouveauLibelle;
        this.echeance = nouvelleEcheance;
    }

    /**
     * Marque la tâche faite ou à faire.
     *
     * @return faux si elle était déjà dans cet état
     */
    public boolean marquer(boolean estFaite, Utilisateur auteur) {
        if (estFaite == faite) {
            return false;
        }
        faite = estFaite;
        faitePar = estFaite ? auteur : null;
        faiteLe = estFaite ? Instant.now() : null;
        return true;
    }

    /** À faire et dont l'échéance est passée. */
    public boolean isEnRetard(LocalDate aujourdhui) {
        return !faite && echeance != null && echeance.isBefore(aujourdhui);
    }

    public Long getId() {
        return id;
    }

    public Reunion getReunion() {
        return reunion;
    }

    public int getOrdre() {
        return ordre;
    }

    public String getLibelle() {
        return libelle;
    }

    public LocalDate getEcheance() {
        return echeance;
    }

    public boolean isFaite() {
        return faite;
    }

    public Utilisateur getFaitePar() {
        return faitePar;
    }

    public Instant getFaiteLe() {
        return faiteLe;
    }
}
