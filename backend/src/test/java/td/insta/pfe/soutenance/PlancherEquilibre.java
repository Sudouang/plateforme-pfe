package td.insta.pfe.soutenance;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Function;
import java.util.stream.Collectors;

import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * Plancher de C-07 pour un ensemble de soutenances placées (US-47) : aucun planning qui place ces
 * soutenances ne peut faire moins. C-07 est une somme de carrés, dont le minimum n'est pas zéro ; un
 * pourcentage du total sous-estime donc ce qui reste à gagner, et l'écart à ce plancher le complète.
 *
 * <p>Preuve. Chaque soutenance placée occupe trois sièges de jury (C-02). L'encadrant interne occupe
 * le sien d'office ; les autres sièges vont à des jurés autorisés ({@link CompositionJury}). On
 * oublie toutes les autres contraintes (disponibilités, créneaux, un seul siège par jury, encadrant
 * jamais président de son projet) : le minimum ne peut que baisser. Il reste à répartir les sièges
 * libres entre les jurés autorisés, pour une somme de fonctions convexes de la charge de chacun :
 * donner chaque siège, l'un après l'autre, au juré le moins chargé (charge des autres filières
 * comprise) atteint ce minimum, car le coût d'un siège de plus, 2k + 1, croît avec la charge k.
 */
final class PlancherEquilibre {

    private PlancherEquilibre() {
    }

    static long plancher(ProblemePlanning probleme, ResultatPlanning resultat) {
        Map<Long, ProjetAPlacer> projets = probleme.projets().stream()
                .collect(Collectors.toMap(ProjetAPlacer::id, Function.identity()));
        Map<Long, Long> base = new HashMap<>();
        ScoreSouple.engagementsDesAutresFilieres(probleme.occupations())
                .forEach((id, engagements) -> base.put(id, (long) engagements.size()));
        Map<Long, Long> ajout = new HashMap<>();
        long libres = 0;
        for (Placement p : resultat.placements()) {
            ProjetAPlacer projet = projets.get(p.projetId());
            if (projet.encadrantInterne()) {
                ajout.merge(projet.encadrant().id(), 1L, Long::sum);
                libres += 2;
            } else {
                libres += 3;
            }
        }
        repartir(libres, probleme.jures(), base, ajout);
        long total = 0;
        for (Map.Entry<Long, Long> e : ajout.entrySet()) {
            total += ScoreSouple.equilibre(base.getOrDefault(e.getKey(), 0L), e.getValue());
        }
        return total;
    }

    /** Chaque siège libre au juré le moins chargé ; à charge égale, au plus petit identifiant. */
    private static void repartir(long libres, List<Personne> jures, Map<Long, Long> base, Map<Long, Long> ajout) {
        if (jures.isEmpty()) {
            return;
        }
        Function<Long, Long> charge = id -> base.getOrDefault(id, 0L) + ajout.getOrDefault(id, 0L);
        PriorityQueue<Long> file = new PriorityQueue<>(
                Comparator.comparing(charge).thenComparing(Comparator.naturalOrder()));
        jures.forEach(j -> file.add(j.id()));
        for (long i = 0; i < libres; i++) {
            Long moinsCharge = file.poll();
            ajout.merge(moinsCharge, 1L, Long::sum);
            file.add(moinsCharge);
        }
    }
}
