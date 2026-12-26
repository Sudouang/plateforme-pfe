package td.insta.pfe.soutenance;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ScoreSouple.Poids;

/**
 * Faits du problème que le solveur consulte sans les modifier (US-42), calculés une fois avant le
 * calcul pour que chaque contrainte se vérifie par une simple recherche.
 */
final class DonneesSolveur {

    private record Cle(long id, long creneau) {
    }

    private final Set<Cle> disponibles = new HashSet<>();
    private final Set<Cle> personnesPrises = new HashSet<>();
    private final Set<Cle> sallesPrises = new HashSet<>();
    private final Poids poids;
    private final List<JureSolveur> jures;

    DonneesSolveur(ProblemePlanning probleme, Poids poids, List<JureSolveur> jures,
            List<CreneauSolveur> creneaux) {
        this.poids = poids;
        this.jures = jures;
        Set<Long> personnes = new HashSet<>();
        jures.forEach(j -> personnes.add(j.getId()));
        probleme.projets().forEach(p -> personnes.add(p.encadrant().id()));
        for (CreneauSolveur c : creneaux) {
            for (long id : personnes) {
                if (probleme.disponible(id, c.plage())) {
                    disponibles.add(new Cle(id, c.getId()));
                }
            }
            for (Occupation o : probleme.occupations()) {
                if (o.plage().chevauche(c.plage())) {
                    o.personnes().forEach(id -> personnesPrises.add(new Cle(id, c.getId())));
                    sallesPrises.add(new Cle(o.salleId(), c.getId()));
                }
            }
        }
    }

    /** C-05 : la personne a déclaré une plage qui contient le créneau. */
    boolean disponible(long personne, CreneauSolveur creneau) {
        return disponibles.contains(new Cle(personne, creneau.getId()));
    }

    /** C-03 entre filières : la personne siège déjà ailleurs à cette heure. */
    boolean priseAilleurs(long personne, CreneauSolveur creneau) {
        return personnesPrises.contains(new Cle(personne, creneau.getId()));
    }

    /** C-04 entre filières : la salle accueille déjà une soutenance d'une autre filière. */
    boolean sallePriseAilleurs(SalleSolveur salle, CreneauSolveur creneau) {
        return sallesPrises.contains(new Cle(salle.getId(), creneau.getId()));
    }

    Poids poids() {
        return poids;
    }

    List<JureSolveur> jures() {
        return jures;
    }
}
