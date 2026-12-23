package td.insta.pfe.soutenance;

/**
 * Algorithme de planning (diagramme de séquence 05, patron Stratégie) : le glouton de l'US-41 et
 * le solveur Timefold de l'US-42 résolvent le même problème.
 */
public interface StrategiePlanification {

    ResultatPlanning resoudre(ProblemePlanning probleme);
}
