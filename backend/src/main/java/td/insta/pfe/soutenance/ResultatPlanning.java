package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Map;

import td.insta.pfe.soutenance.ProblemePlanning.Personne;

/**
 * Sortie d'un algorithme de planning : les soutenances placées, celles qui ne l'ont pas été, et le
 * temps de calcul. La contrainte qui bloque est cherchée après le calcul, sur le résultat final
 * ({@link DiagnosticNonPlacees}, US-43).
 */
public record ResultatPlanning(List<Placement> placements, List<NonPlace> nonPlaces, long dureeMs) {

    /** Une soutenance placée : créneau, salle et jury, rôle par rôle. */
    public record Placement(long projetId, long creneauId, long salleId, Map<RoleJury, Personne> jury) {
    }

    /** Une soutenance non placée ; le motif est établi ensuite par {@link DiagnosticNonPlacees} (US-43). */
    public record NonPlace(long projetId) {
    }
}
