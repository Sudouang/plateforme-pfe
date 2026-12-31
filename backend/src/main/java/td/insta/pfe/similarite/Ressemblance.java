package td.insta.pfe.similarite;

import java.util.List;

/**
 * Un sujet de référence et sa ressemblance avec le sujet comparé (US-57).
 *
 * @param score de 0 (rien en commun) à 1 (mêmes mots, dans les mêmes proportions)
 * @param motsCommuns les mots qui comptent le plus dans ce score, tels qu'écrits dans la référence
 */
public record Ressemblance(TexteSujet reference, double score, List<String> motsCommuns) {
}
