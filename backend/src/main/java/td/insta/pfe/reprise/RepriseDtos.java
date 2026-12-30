package td.insta.pfe.reprise;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import td.insta.pfe.binome.Groupe;

/** Échanges de l'API des projets repris (US-80). */
public final class RepriseDtos {

    private RepriseDtos() {
    }

    /**
     * Un projet non soutenu d'une année passée, avec ceux de ses étudiants qui peuvent encore le reprendre.
     * {@code refus} : pourquoi il ne peut pas être repris pour l'instant, sinon null.
     */
    public record AReprendre(Long projetId, String filiere, String annee, String titre, String encadrant,
            boolean encadrantParti, List<String> etudiants, String refus) {
    }

    /**
     * Un projet repris cette année. {@code auteurOrigine} : premier auteur du sujet, si l'encadrant a changé ;
     * {@code nonAnnulable} : pourquoi la reprise ne s'annule plus, sinon null.
     */
    public record Repris(Long projetId, String filiere, String titre, String encadrant, String auteurOrigine,
            List<String> etudiants, String anneeOrigine, Instant reprisLe, String reprisPar, String nonAnnulable) {
    }

    public record Reprises(String annee, List<AReprendre> aReprendre, List<Repris> repris) {
    }

    /**
     * Ce que le responsable doit confirmer. Le code change avec la situation (un vœu de plus, un projet
     * de plus pour l'encadrant) : une confirmation donnée sur un écran dépassé ne vaut donc pas.
     */
    public record Confirmation(String code, String texte) {
    }

    /** Un membre de l'ancien groupe : {@code refus} s'il ne peut pas reprendre le projet, sinon null. */
    public record Membre(Long id, String nom, String matricule, String refus, Confirmation confirmation) {
    }

    /** Un encadrant possible ; {@code capacite} null : sans limite ; {@code encadres} : ses projets cette année. */
    public record EncadrantPossible(Long id, String nom, String entreprise, Integer capacite, long encadres,
            Confirmation confirmation) {
    }

    /**
     * Tout ce qu'il faut pour décider d'une reprise. {@code encadrants} : l'encadrant actuel seul, ou, s'il
     * est parti, ceux qui peuvent le remplacer ; {@code planning} : l'effet sur le planning de l'année, ou null.
     */
    public record Preparation(Long projetId, String filiere, String annee, String anneeActive, String titre,
            String encadrant, boolean encadrantParti, String auteurOrigine, String refus, List<Membre> membres,
            List<Confirmation> confirmations, List<EncadrantPossible> encadrants, String planning) {
    }

    /** {@code encadrantId} : le remplaçant d'un encadrant parti, sinon null. */
    public record DemandeReprise(@NotEmpty @Size(max = Groupe.TAILLE_MAX) Set<@NotNull Long> etudiants,
            Long encadrantId, @NotNull Set<@NotNull String> confirmations) {
    }
}
