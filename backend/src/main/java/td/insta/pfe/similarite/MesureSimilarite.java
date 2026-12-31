package td.insta.pfe.similarite;

import java.util.List;

/**
 * Le calcul de ressemblance entre sujets, séparé de tout le reste (US-57) : il ne connaît ni la base, ni le
 * seuil, ni les écrans. Une autre mesure pourra ainsi être évaluée sur les mêmes paires (US-56).
 */
public interface MesureSimilarite {

    /** Prépare les sujets de référence une seule fois, pour leur comparer ensuite plusieurs sujets. */
    Index indexer(List<TexteSujet> references);

    /** Des sujets de référence prêts à être comparés. */
    interface Index {

        /** Toutes les références, de la plus proche à la moins proche, sans le sujet lui-même. */
        List<Ressemblance> comparer(TexteSujet sujet);
    }
}
