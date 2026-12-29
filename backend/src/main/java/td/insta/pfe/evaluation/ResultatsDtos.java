package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import td.insta.pfe.evaluation.GrilleEvaluationDtos.CritereVue;
import td.insta.pfe.soutenance.RoleJury;

/** Les résultats des soutenances (US-51), pour le responsable de la filière et l'administrateur. */
public final class ResultatsDtos {

    private ResultatsDtos() {
    }

    public record Resultats(String annee, List<ResultatsFiliere> filieres) {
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
     * @param vousSiegez la personne connectée est membre de ce jury : les notes des autres ne sont pas envoyées
     * @param noteFinale sur 20, au centième ; {@code null} tant qu'une seule note manque
     */
    public record ResultatSoutenance(Long id, String projet, List<String> etudiants, LocalDate date,
            LocalTime heureDebut, LocalTime heureFin, String salle, boolean commencee, boolean vousSiegez,
            int notesSaisies, int notesAttendues, BigDecimal noteFinale, List<ResultatJure> jury) {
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
