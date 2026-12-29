package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.CritereVue;
import td.insta.pfe.soutenance.RoleJury;

/** Les résultats des soutenances (US-51) et leur validation (US-52), pour le responsable de la filière et l'administrateur. */
public final class ResultatsDtos {

    private ResultatsDtos() {
    }

    /**
     * @param annee celle dont les résultats sont lus ; {@code null} si aucune n'est choisie ni active
     * @param annees celles que l'on peut choisir (US-54), la plus récente d'abord
     */
    public record Resultats(AnneeLue annee, List<AnneeLue> annees, List<ResultatsFiliere> filieres) {
    }

    /** Une année proposée à la lecture ; seuls les résultats de l'année active se modifient (US-54). */
    public record AnneeLue(Long id, String libelle, EtatAnnee etat) {

        static AnneeLue de(AnneeUniversitaire a) {
            EtatAnnee autre = a.isArchivee() ? EtatAnnee.ARCHIVEE : EtatAnnee.NON_ACTIVE;
            return new AnneeLue(a.getId(), a.getLibelle(), a.isActive() ? EtatAnnee.ACTIVE : autre);
        }
    }

    public enum EtatAnnee {
        ACTIVE, NON_ACTIVE, ARCHIVEE
    }

    /**
     * @param publie le planning de la filière est publié
     * @param grille la filière a une grille d'évaluation
     * @param nonPlacees projets sans soutenance dans le planning publié : ils n'ont pas de résultat
     * @param soutenances vide s'il manque le planning publié ou la grille
     */
    public record ResultatsFiliere(Long filiereId, String code, String nom, boolean publie, boolean grille,
            int nonPlacees, List<CritereVue> criteres, List<ResultatSoutenance> soutenances) {
    }

    /**
     * @param commencee l'heure de début est atteinte, à l'heure de N'Djamena : le jury peut noter
     * @param vousSiegez la personne connectée est membre de ce jury : les notes des autres ne sont envoyées
     *        qu'après la publication
     * @param noteFinale sur 20, au centième ; {@code null} tant qu'une seule note manque ;
     *        une fois validée, celle enregistrée, qui ne se recalcule plus
     * @param versionNotes à renvoyer pour valider : elle révèle une note changée depuis l'affichage
     * @param validation la validation en cours, ou {@code null}
     * @param annulations les validations annulées, la plus récente d'abord
     * @param quiValide qui peut valider à la place de la personne connectée, si elle siège ; {@code null} sinon,
     *        une fois le résultat publié, ou si l'année n'est plus active
     */
    public record ResultatSoutenance(Long id, String projet, List<String> etudiants, LocalDate date,
            LocalTime heureDebut, LocalTime heureFin, String salle, boolean commencee, boolean vousSiegez,
            int notesSaisies, int notesAttendues, BigDecimal noteFinale, List<ResultatJure> jury,
            long versionNotes, ValidationVue validation, List<AnnulationVue> annulations, String quiValide) {
    }

    /** @param publieeLe date de la publication, avec son auteur ; {@code null} si elle reste à faire */
    public record ValidationVue(Long id, Instant valideeLe, String valideePar, Instant publieeLe,
            String publieePar) {
    }

    /** @param motif {@code null} pour une personne qui siège, avant la publication : il peut citer les autres */
    public record AnnulationVue(BigDecimal noteFinale, Instant valideeLe, String valideePar, Instant annuleeLe,
            String annuleePar, String motif) {
    }

    /** @param versionNotes celle du résultat affiché */
    public record DemandeValidation(long versionNotes) {
    }

    /** @param motif interne, de 10 à 500 caractères */
    public record DemandeAnnulation(Long validationId, String motif) {
    }

    /**
     * @param notes dans l'ordre des critères de la grille, {@code null} pour un critère pas encore noté ;
     *        la liste entière est {@code null} quand la personne connectée n'a pas à les voir
     * @param moyenne la moyenne exacte du juré, non arrondie, si ses notes sont envoyées et complètes
     */
    public record ResultatJure(RoleJury role, String nom, boolean vous, int notesSaisies, List<BigDecimal> notes,
            BigDecimal moyenne) {
    }
}
