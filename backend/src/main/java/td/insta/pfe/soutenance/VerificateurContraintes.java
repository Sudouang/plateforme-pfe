package td.insta.pfe.soutenance;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * Contrôle des contraintes dures C-01 à C-06 (cahier des charges, 6.3) sur un résultat, quel que
 * soit l'algorithme : critère de l'US-41, puis de l'US-42 et de la comparaison des deux. US-75 : le
 * président, le rapporteur et l'examinateur viennent de la liste des jurés autorisés de la filière
 * ({@link ProblemePlanning#jures()}) ; l'encadrant interne siège d'office, même hors liste.
 */
@Component
public class VerificateurContraintes {

    private final CompositionJury composition;

    public VerificateurContraintes(CompositionJury composition) {
        this.composition = composition;
    }

    /** Les violations trouvées, en clair ; une liste vide si toutes les contraintes dures tiennent. */
    public List<String> violations(ProblemePlanning probleme, ResultatPlanning resultat) {
        List<String> violations = new ArrayList<>();
        Map<Long, ProjetAPlacer> projets = probleme.projets().stream()
                .collect(Collectors.toMap(ProjetAPlacer::id, Function.identity()));
        Map<Long, Plage> plages = probleme.creneaux().stream()
                .collect(Collectors.toMap(CreneauPlanning::id, CreneauPlanning::plage));
        Set<Long> jures = probleme.jures().stream().map(Personne::id).collect(Collectors.toSet());

        Set<Long> vus = new HashSet<>();
        resultat.nonPlaces().forEach(n -> vus.add(n.projetId()));
        for (Placement p : resultat.placements()) {
            ProjetAPlacer projet = projets.get(p.projetId());
            Plage plage = plages.get(p.creneauId());
            if (!vus.add(p.projetId())) {
                violations.add("C-06 : le projet " + p.projetId() + " est placé deux fois.");
            }
            verifierJury(probleme, projet, p, plage, jures, violations);
        }
        if (!vus.equals(projets.keySet())) {
            violations.add("Des projets ne sont ni placés ni signalés comme non placés.");
        }
        verifierConflits(resultat.placements(), plages, probleme.occupations(), violations);
        return violations;
    }

    private void verifierJury(ProblemePlanning probleme, ProjetAPlacer projet, Placement p, Plage plage,
            Set<Long> jures, List<String> violations) {
        String ici = " (projet " + p.projetId() + ")";
        Personne encadrant = p.jury().get(RoleJury.ENCADRANT);
        if (projet.encadrantInterne() && (encadrant == null || encadrant.id() != projet.encadrant().id())) {
            violations.add("C-01 : l'encadrant ne fait pas partie du jury" + ici + ".");
        }
        if (!projet.encadrantInterne() && !p.jury().containsKey(RoleJury.EXAMINATEUR)) {
            violations.add("C-01 : l'encadrant externe n'est pas remplacé par un examinateur" + ici + ".");
        }
        Set<Long> membres = p.jury().values().stream().map(Personne::id).collect(Collectors.toSet());
        if (membres.size() != composition.taille() || p.jury().size() != composition.taille()) {
            violations.add("C-02 : le jury ne compte pas " + composition.taille() + " membres distincts" + ici + ".");
        }
        p.jury().forEach((role, membre) -> {
            if (role != RoleJury.ENCADRANT && !jures.contains(membre.id())) {
                violations.add("Le " + role + " n'est pas dans la liste des jurés autorisés de la filière" + ici + ".");
            }
            if (!probleme.disponible(membre.id(), plage)) {
                violations.add("C-05 : " + membre.nom() + " n'est pas disponible" + ici + ".");
            }
        });
    }

    private static void verifierConflits(List<Placement> placements, Map<Long, Plage> plages,
            List<Occupation> autres, List<String> violations) {
        List<Occupation> toutes = new ArrayList<>(autres);
        for (Placement p : placements) {
            Plage plage = plages.get(p.creneauId());
            Set<Long> personnes = p.jury().values().stream().map(Personne::id).collect(Collectors.toSet());
            for (Occupation o : toutes) {
                if (o.plage().chevauche(plage)) {
                    if (o.salleId() == p.salleId()) {
                        violations.add("C-04 : la salle " + p.salleId() + " accueille deux soutenances à la fois.");
                    }
                    if (o.personnes().stream().anyMatch(personnes::contains)) {
                        violations.add("C-03 : un enseignant participe à deux soutenances à la fois (projet "
                                + p.projetId() + ").");
                    }
                }
            }
            toutes.add(new Occupation(plage, p.salleId(), personnes));
        }
    }
}
