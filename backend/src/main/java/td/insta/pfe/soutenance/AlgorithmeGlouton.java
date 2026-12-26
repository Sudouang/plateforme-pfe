package td.insta.pfe.soutenance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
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
 * charge = jurys déjà attribués + projets encadrés qui restent à placer, puis ordre alphabétique.
 * Les heures sont comparées avec {@link Plage#chevauche}, sur toutes les filières.
 */
@Component
public class AlgorithmeGlouton implements StrategiePlanification {

    /** Jusqu'où une soutenance a pu aller : sert à dire ce qui bloque (cahier des charges, 6.5). */
    private static final int ENCADRANT_INDISPONIBLE = 0;
    private static final int ENCADRANT_PRIS = 1;
    private static final int SALLE_MANQUANTE = 2;
    private static final int JURY_INCOMPLET = 3;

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
                    () -> nonPlaces.add(new NonPlace(projet.id(), calcul.motif(projet))));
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
        private final Map<Long, Integer> etapes = new HashMap<>();

        Calcul(ProblemePlanning probleme) {
            this.probleme = probleme;
            this.creneaux = probleme.creneaux().stream()
                    .sorted(Comparator.comparing((CreneauPlanning c) -> c.plage().date())
                            .thenComparing(c -> c.plage().debut()).thenComparingLong(CreneauPlanning::id))
                    .toList();
            this.salles = probleme.salles().stream()
                    .sorted(Comparator.comparing(SallePlanning::nom).thenComparingLong(SallePlanning::id)).toList();
            this.occupations = new ArrayList<>(probleme.occupations());
            probleme.projets().forEach(p -> charge.merge(p.encadrant().id(), 1, Integer::sum));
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
            int etape = projet.encadrantInterne() ? ENCADRANT_INDISPONIBLE : SALLE_MANQUANTE;
            for (CreneauPlanning creneau : creneaux) {
                Plage plage = creneau.plage();
                if (projet.encadrantInterne()) {
                    if (!probleme.disponible(encadrant, plage)) {
                        continue;
                    }
                    etape = Math.max(etape, ENCADRANT_PRIS);
                    if (occupee(encadrant, plage)) {
                        continue;
                    }
                }
                etape = Math.max(etape, SALLE_MANQUANTE);
                Optional<SallePlanning> salle = salles.stream().filter(s -> !salleOccupee(s.id(), plage)).findFirst();
                if (salle.isEmpty()) {
                    continue;
                }
                etape = Math.max(etape, JURY_INCOMPLET);
                List<Personne> candidats = probleme.jures().stream()
                        .filter(j -> j.id() != encadrant && probleme.disponible(j.id(), plage)
                                && !occupee(j.id(), plage))
                        .sorted(Comparator.comparingInt((Personne j) -> charge.getOrDefault(j.id(), 0))
                                .thenComparing(Personne::nom).thenComparingLong(Personne::id))
                        .toList();
                if (candidats.size() < libres.size()) {
                    continue;
                }
                return Optional.of(retenir(projet, places, candidats, creneau, salle.get()));
            }
            etapes.put(projet.id(), etape);
            return Optional.empty();
        }

        private Placement retenir(ProjetAPlacer projet, List<Place> places, List<Personne> candidats,
                CreneauPlanning creneau, SallePlanning salle) {
            Map<RoleJury, Personne> jury = new EnumMap<>(RoleJury.class);
            int suivant = 0;
            for (Place place : places) {
                Personne membre = place.libre() ? candidats.get(suivant++) : place.dOffice();
                jury.put(place.role(), membre);
                if (place.libre()) {
                    charge.merge(membre.id(), 1, Integer::sum);
                }
            }
            Set<Long> personnes = new HashSet<>();
            jury.values().forEach(p -> personnes.add(p.id()));
            occupations.add(new Occupation(creneau.plage(), salle.id(), personnes));
            return new Placement(projet.id(), creneau.id(), salle.id(), jury);
        }

        String motif(ProjetAPlacer projet) {
            String nom = projet.encadrant().nom();
            return switch (etapes.get(projet.id())) {
                case ENCADRANT_INDISPONIBLE -> "L'encadrant " + nom
                        + " n'a indiqué aucune disponibilité sur les créneaux de la période.";
                case ENCADRANT_PRIS -> "L'encadrant " + nom
                        + " est déjà pris sur tous les créneaux où il est disponible.";
                case SALLE_MANQUANTE -> "Aucune salle n'est libre sur les créneaux possibles.";
                default -> "Pas assez de jurés autorisés disponibles et libres pour compléter le jury.";
            };
        }

        private boolean occupee(long personne, Plage plage) {
            return occupations.stream().anyMatch(o -> o.personnes().contains(personne) && o.plage().chevauche(plage));
        }

        private boolean salleOccupee(long salle, Plage plage) {
            return occupations.stream().anyMatch(o -> o.salleId() == salle && o.plage().chevauche(plage));
        }
    }
}
