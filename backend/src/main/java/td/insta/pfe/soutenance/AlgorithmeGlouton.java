package td.insta.pfe.soutenance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import td.insta.pfe.soutenance.CompositionJury.Place;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * Algorithme glouton de référence (US-41, cahier des charges 6.4) : les soutenances sont placées une
 * par une, sans retour en arrière, la plus contrainte d'abord (celle dont l'encadrant a le moins de
 * créneaux possibles).
 *
 * <p>Pour chacune, on prend le premier créneau où l'encadrant est disponible et libre (C-05, C-03),
 * la première salle libre (C-04), puis les jurés disponibles et libres de plus faible charge (C-02) :
 * charge = jurys déjà attribués + tous les projets encadrés dans la filière, placés ou non, car
 * l'encadrant siège aussi dans le jury de chacun ; puis ordre alphabétique. Cette règle est dans
 * {@link CompositionJury}, que le placement à la main (US-77) suit aussi. Les heures sont comparées avec {@link Plage#chevauche}, sur toutes les filières.
 */
@Component
public class AlgorithmeGlouton implements StrategiePlanification {

    private final CompositionJury composition;

    public AlgorithmeGlouton(CompositionJury composition) {
        this.composition = composition;
    }

    @Override
    public ResultatPlanning resoudre(ProblemePlanning probleme) {
        long debut = System.nanoTime();
        Calcul calcul = new Calcul(probleme);
        List<ProjetAPlacer> ordre = probleme.projets().stream()
                .sorted(Comparator.comparingLong(calcul::possibilites).thenComparingLong(ProjetAPlacer::id))
                .toList();
        List<Placement> placements = new ArrayList<>();
        List<NonPlace> nonPlaces = new ArrayList<>();
        for (ProjetAPlacer projet : ordre) {
            calcul.placer(projet).ifPresentOrElse(placements::add,
                    () -> nonPlaces.add(new NonPlace(projet.id())));
        }
        return new ResultatPlanning(placements, nonPlaces, (System.nanoTime() - debut) / 1_000_000);
    }

    /** État d'un calcul : occupations des personnes et des salles, charge de chacun. */
    private final class Calcul {

        private final ProblemePlanning probleme;
        private final List<CreneauPlanning> creneaux;
        private final List<SallePlanning> salles;
        private final List<Occupation> occupations;
        private final Map<Long, Integer> charge = new HashMap<>();

        Calcul(ProblemePlanning probleme) {
            this.probleme = probleme;
            this.creneaux = probleme.creneaux().stream()
                    .sorted(Comparator.comparing((CreneauPlanning c) -> c.plage().date())
                            .thenComparing(c -> c.plage().debut()).thenComparingLong(CreneauPlanning::id))
                    .toList();
            this.salles = probleme.salles().stream()
                    .sorted(Comparator.comparing(SallePlanning::nom).thenComparingLong(SallePlanning::id)).toList();
            this.occupations = new ArrayList<>(probleme.occupations());
            charge.putAll(composition.chargeInitiale(probleme.projets()));
        }

        /** Nombre de créneaux où l'encadrant interne est disponible et libre ; tous pour un externe. */
        long possibilites(ProjetAPlacer projet) {
            if (!projet.encadrantInterne()) {
                return creneaux.size();
            }
            long id = projet.encadrant().id();
            return creneaux.stream().filter(c -> probleme.disponible(id, c.plage()) && !occupee(id, c.plage()))
                    .count();
        }

        Optional<Placement> placer(ProjetAPlacer projet) {
            List<Place> places = composition.places(projet);
            List<Place> libres = places.stream().filter(Place::libre).toList();
            long encadrant = projet.encadrant().id();
            for (CreneauPlanning creneau : creneaux) {
                Plage plage = creneau.plage();
                if (projet.encadrantInterne() && (!probleme.disponible(encadrant, plage) || occupee(encadrant, plage))) {
                    continue;
                }
                Optional<SallePlanning> salle = salles.stream().filter(s -> !salleOccupee(s.id(), plage)).findFirst();
                if (salle.isEmpty()) {
                    continue;
                }
                List<Personne> candidats = composition.candidats(probleme.jures(), encadrant,
                        j -> probleme.disponible(j.id(), plage) && !occupee(j.id(), plage), charge);
                if (candidats.size() < libres.size()) {
                    continue;
                }
                return Optional.of(retenir(projet, places, candidats, creneau, salle.get()));
            }
            return Optional.empty();
        }

        private Placement retenir(ProjetAPlacer projet, List<Place> places, List<Personne> candidats,
                CreneauPlanning creneau, SallePlanning salle) {
            Map<RoleJury, Personne> jury = composition.composer(places, candidats);
            places.stream().filter(Place::libre)
                    .forEach(place -> charge.merge(jury.get(place.role()).id(), 1, Integer::sum));
            Set<Long> personnes = new HashSet<>();
            jury.values().forEach(p -> personnes.add(p.id()));
            occupations.add(new Occupation(creneau.plage(), salle.id(), personnes));
            return new Placement(projet.id(), creneau.id(), salle.id(), jury);
        }

        private boolean occupee(long personne, Plage plage) {
            return occupations.stream().anyMatch(o -> o.personnes().contains(personne) && o.plage().chevauche(plage));
        }

        private boolean salleOccupee(long salle, Plage plage) {
            return occupations.stream().anyMatch(o -> o.salleId() == salle && o.plage().chevauche(plage));
        }
    }
}
