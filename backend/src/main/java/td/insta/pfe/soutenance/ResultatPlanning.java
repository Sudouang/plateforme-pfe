package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Map;

import td.insta.pfe.soutenance.ProblemePlanning.Personne;

/**
 * Sortie d'un algorithme de planning : les soutenances placées, celles qui ne l'ont pas été avec
 * la contrainte qui bloque (cahier des charges, 6.5), et le temps de calcul.
 */
public record ResultatPlanning(List<Placement> placements, List<NonPlace> nonPlaces, long dureeMs) {

    /** Une soutenance placée : créneau, salle et jury, rôle par rôle. */
    public record Placement(long projetId, long creneauId, long salleId, Map<RoleJury, Personne> jury) {
    }

    public record NonPlace(long projetId, String motif) {
    }
}
