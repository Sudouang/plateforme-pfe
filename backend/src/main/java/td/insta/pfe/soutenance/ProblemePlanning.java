package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Données d'entrée du planning d'une filière (cahier des charges, 6.1), sans lien avec la base :
 * l'algorithme glouton (US-41) et le solveur Timefold (US-42) reçoivent le même problème.
 *
 * @param projets projets à soutenir
 * @param creneaux créneaux de la période de la filière
 * @param salles salles actives
 * @param jures enseignants et responsables actifs de l'INSTA, toutes filières (H-18)
 * @param disponibilites plages de disponibilité de chaque personne (H-12) ; sans plage, indisponible (H-13)
 * @param occupations soutenances déjà placées dans les autres filières : leurs salles et leurs jurés
 *        sont pris à ces heures (C-03 et C-04 sur toutes les filières)
 */
public record ProblemePlanning(List<ProjetAPlacer> projets, List<CreneauPlanning> creneaux,
        List<SallePlanning> salles, List<Personne> jures, Map<Long, List<Plage>> disponibilites,
        List<Occupation> occupations) {

    /** Une personne, avec le nom qui départage deux candidats de même charge. */
    public record Personne(long id, String nom) {
    }

    /** Un projet et son encadrant ; un encadrant externe ne siège pas d'office (H-17). */
    public record ProjetAPlacer(long id, Personne encadrant, boolean encadrantInterne) {
    }

    public record CreneauPlanning(long id, Plage plage) {
    }

    public record SallePlanning(long id, String nom) {
    }

    /** Une soutenance d'une autre filière : sa salle et ses jurés sont occupés pendant la plage. */
    public record Occupation(Plage plage, long salleId, Set<Long> personnes) {
    }

    /** Vrai si la personne a déclaré une plage qui contient entièrement ce créneau (C-05). */
    boolean disponible(long personneId, Plage creneau) {
        return disponibilites.getOrDefault(personneId, List.of()).stream().anyMatch(p -> p.contient(creneau));
    }
}
