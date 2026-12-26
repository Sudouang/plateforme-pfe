package td.insta.pfe.soutenance;

import java.time.LocalTime;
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
 * @param jures jurés autorisés de la filière encore actifs, enseignants ou responsables de n'importe
 *        quel département (H-18 modifiée par H-21, US-75) : seuls candidats au rôle de président, de
 *        rapporteur ou d'examinateur ; l'encadrant interne siège d'office même s'il n'y figure pas
 * @param disponibilites plages de disponibilité de chaque personne (H-12) ; sans plage, indisponible (H-13)
 * @param occupations soutenances déjà placées dans les autres filières : leurs salles et leurs jurés
 *        sont pris à ces heures (C-03 et C-04 sur toutes les filières), et elles comptent dans les
 *        contraintes souples C-07, C-08 et C-10 (US-42)
 * @param preferences ce qui ne sert qu'aux contraintes souples (US-42)
 */
public record ProblemePlanning(List<ProjetAPlacer> projets, List<CreneauPlanning> creneaux,
        List<SallePlanning> salles, List<Personne> jures, Map<Long, List<Plage>> disponibilites,
        List<Occupation> occupations, Preferences preferences) {

    /** Problème sans données pour les contraintes souples (tests des contraintes dures, US-41). */
    public ProblemePlanning(List<ProjetAPlacer> projets, List<CreneauPlanning> creneaux, List<SallePlanning> salles,
            List<Personne> jures, Map<Long, List<Plage>> disponibilites, List<Occupation> occupations) {
        this(projets, creneaux, salles, jures, disponibilites, occupations, Preferences.AUCUNE);
    }

    /** Une personne, avec le nom qui départage deux candidats de même charge. */
    public record Personne(long id, String nom) {
    }

    /**
     * Un projet et son encadrant ; un encadrant externe ne siège pas d'office (H-17).
     *
     * @param domaine domaine du sujet, comparé aux spécialités du président et du rapporteur (C-09) ;
     *        {@code null} si le sujet n'en a pas
     */
    public record ProjetAPlacer(long id, Personne encadrant, boolean encadrantInterne, String domaine) {

        public ProjetAPlacer(long id, Personne encadrant, boolean encadrantInterne) {
            this(id, encadrant, encadrantInterne, null);
        }
    }

    public record CreneauPlanning(long id, Plage plage) {
    }

    public record SallePlanning(long id, String nom) {
    }

    /** Une soutenance d'une autre filière : sa salle et ses jurés sont occupés pendant la plage. */
    public record Occupation(Plage plage, long salleId, Set<Long> personnes) {
    }

    /**
     * Données des contraintes souples (US-42).
     *
     * @param specialites spécialités de chaque juré (US-74), déjà normalisées par {@code Textes.normaliser}
     * @param pauseDebut début de la pause de midi de la filière, ou {@code null} : elle ne compte pas
     *        comme un trou (C-08)
     * @param pauseFin fin de la pause de midi, ou {@code null}
     */
    public record Preferences(Map<Long, Set<String>> specialites, LocalTime pauseDebut, LocalTime pauseFin) {

        public static final Preferences AUCUNE = new Preferences(Map.of(), null, null);

        Set<String> specialitesDe(long personneId) {
            return specialites.getOrDefault(personneId, Set.of());
        }
    }

    /** Vrai si la personne a déclaré une plage qui contient entièrement ce créneau (C-05). */
    boolean disponible(long personneId, Plage creneau) {
        return disponibilites.getOrDefault(personneId, List.of()).stream().anyMatch(p -> p.contient(creneau));
    }
}
