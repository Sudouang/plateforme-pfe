package td.insta.pfe.soutenance;

import java.util.ArrayList;
import java.util.List;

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

    /** Nombre de membres distincts du jury (C-02). */
    public int taille() {
        return 3;
    }
}
