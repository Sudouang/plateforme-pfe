package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.NotNull;

/** Objets échangés avec le dialogue « Jurés autorisés » (US-75). */
public final class JuresDtos {

    private JuresDtos() {
    }

    /** Les identifiants des jurés cochés : la liste est remplacée en entier. */
    public record DemandeJures(@NotNull Set<@NotNull Long> jures) {
    }

    /**
     * Un enseignant ou un responsable, candidat juré de la filière.
     *
     * @param departement son département, ou {@code null} s'il n'a pas de profil enseignant
     * @param duDepartement il appartient au département de la filière : coché dans la proposition
     * @param encadreUnProjet il encadre un projet de la filière cette année : il siège d'office dans
     *        ce jury, même hors liste
     * @param actif compte actif avec le rôle enseignant ou responsable ; sinon, gardé dans la liste
     *        mais ignoré à la génération
     * @param autorise coché : dans la liste enregistrée, ou dans la proposition si elle ne l'est pas
     */
    public record JureVue(Long id, String nom, String departement, boolean duDepartement, boolean encadreUnProjet,
            boolean actif, boolean autorise) {
    }

    /**
     * @param enregistree la liste a été enregistrée ; sinon, {@code jures} est une proposition et la
     *        génération du planning est refusée
     * @param encadrantExterne un projet de la filière a un encadrant externe : il faut alors 3 jurés
     *        (président, rapporteur et examinateur)
     * @param minimum nombre de jurés actifs exigé pour enregistrer
     */
    public record JuresFiliere(Long filiereId, String code, String nom, String departement, boolean enregistree,
            Instant dateModification, String auteur, boolean encadrantExterne, int minimum, List<JureVue> jures) {
    }
}
