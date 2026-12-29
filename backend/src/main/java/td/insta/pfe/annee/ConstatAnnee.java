package td.insta.pfe.annee;

import java.util.List;
import java.util.stream.Stream;

/**
 * Ce qui reste à finir dans une année (US-54).
 *
 * @param bloquant l'archivage est refusé tant que ce point n'est pas réglé
 * @param titre avec le nombre d'éléments, par exemple « 2 sujets attendent une décision »
 * @param conseil quoi faire, ou ce que l'archivage rendrait définitif
 */
public record ConstatAnnee(boolean bloquant, String titre, String conseil, List<Element> elements) {

    /**
     * @param cle identifie l'élément et son état, sans aucune note : elle sert à voir si la liste a changé
     * @param nom affiché à l'administrateur
     */
    public record Element(String cle, String nom) {
    }

    /**
     * Le constat, ou rien s'il ne concerne aucun élément. Le titre est le nombre d'éléments, suivi de
     * {@code singulier} ou de {@code pluriel}.
     */
    public static Stream<ConstatAnnee> siPresent(boolean bloquant, String singulier, String pluriel, String conseil,
            List<Element> elements) {
        int nombre = elements.size();
        return nombre == 0 ? Stream.empty() : Stream.of(new ConstatAnnee(bloquant,
                nombre + " " + (nombre > 1 ? pluriel : singulier), conseil, elements));
    }
}
