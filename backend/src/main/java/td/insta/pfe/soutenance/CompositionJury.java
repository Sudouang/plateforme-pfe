package td.insta.pfe.soutenance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;

/**
 * Règle de composition du jury, regroupée ici seule pour pouvoir la changer si l'INSTA en décide
 * autrement (par exemple H-16, US-73) : les algorithmes ne connaissent que cette classe.
 *
 * <p>Cahier des charges (6.2, C-01, C-02) : un président, un rapporteur et l'encadrant, membre
 * d'office, soit 3 membres distincts. Seule exception (H-17, à confirmer) : si l'encadrant est
 * externe, un enseignant de l'INSTA prend la troisième place comme examinateur ; l'encadrant externe
 * pourra être invité par la convocation (sprint 7), son absence ne bloque rien.
 *
 * <p>Le choix des membres y est aussi : les candidats sont rangés par charge (jurys déjà attribués et
 * tous les projets encadrés dans la filière, placés ou non, car l'encadrant siège dans le jury de
 * chacun), puis par nom. Le glouton et le placement à la main (US-77) suivent cette même règle.
 */
@Component
public class CompositionJury {

    /** Une place du jury : déjà occupée d'office, ou à pourvoir par l'algorithme. */
    public record Place(RoleJury role, Personne dOffice) {

        public boolean libre() {
            return dOffice == null;
        }
    }

    /** Les places du jury du projet, dans l'ordre où les pourvoir. */
    public List<Place> places(ProjetAPlacer projet) {
        List<Place> places = new ArrayList<>();
        if (projet.encadrantInterne()) {
            places.add(new Place(RoleJury.ENCADRANT, projet.encadrant()));
        }
        places.add(new Place(RoleJury.PRESIDENT, null));
        places.add(new Place(RoleJury.RAPPORTEUR, null));
        if (!projet.encadrantInterne()) {
            places.add(new Place(RoleJury.EXAMINATEUR, null));
        }
        return places;
    }

    /** Charge de départ : un par projet encadré, placé ou non. */
    public Map<Long, Integer> chargeInitiale(Collection<ProjetAPlacer> projets) {
        Map<Long, Integer> charge = new HashMap<>();
        projets.forEach(p -> charge.merge(p.encadrant().id(), 1, Integer::sum));
        return charge;
    }

    /**
     * Les jurés qui peuvent prendre une place libre, du plus au moins prioritaire : charge la plus
     * faible, puis nom, puis identifiant. L'encadrant du projet n'en fait jamais partie.
     *
     * @param libre le juré est disponible et ne siège pas ailleurs à cette heure
     */
    public List<Personne> candidats(Collection<Personne> jures, long encadrant, Predicate<Personne> libre,
            Map<Long, Integer> charge) {
        return jures.stream().filter(j -> j.id() != encadrant && libre.test(j))
                .sorted(Comparator.comparingInt((Personne j) -> charge.getOrDefault(j.id(), 0))
                        .thenComparing(Personne::nom).thenComparingLong(Personne::id))
                .toList();
    }

    /**
     * Le jury : chaque place d'office à son titulaire, chaque place libre, dans l'ordre de
     * {@link #places}, au candidat suivant. Il faut au moins autant de candidats que de places libres.
     */
    public Map<RoleJury, Personne> composer(List<Place> places, List<Personne> candidats) {
        Map<RoleJury, Personne> jury = new EnumMap<>(RoleJury.class);
        int suivant = 0;
        for (Place place : places) {
            jury.put(place.role(), place.libre() ? candidats.get(suivant++) : place.dOffice());
        }
        return jury;
    }

    /** Nombre de membres distincts du jury (C-02). */
    public int taille() {
        return 3;
    }
}
