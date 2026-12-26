package td.insta.pfe.soutenance;

import java.util.Comparator;

import td.insta.pfe.soutenance.ScoreSouple.Penalites;
import td.insta.pfe.soutenance.ScoreSouple.Poids;

/**
 * Ce qui permet de comparer deux plannings du même problème (US-42), dans cet ordre : d'abord le
 * nombre de contraintes dures violées, puis le nombre de soutenances placées, puis, seulement si ces
 * deux nombres sont égaux, la pénalité souple. Placer une soutenance de plus peut ajouter des
 * pénalités souples : ce n'est pas pour autant un planning moins bon.
 *
 * @param violations contraintes dures violées (C-01 à C-06), selon {@link VerificateurContraintes}
 * @param placees soutenances placées
 * @param penalites valeur de chaque contrainte souple
 * @param total pénalité souple pondérée (H-20)
 */
public record BilanPlanning(int violations, int placees, Penalites penalites, long total) {

    /** Du meilleur au moins bon. */
    public static final Comparator<BilanPlanning> DU_MEILLEUR = Comparator.comparingInt(BilanPlanning::violations)
            .thenComparing(Comparator.comparingInt(BilanPlanning::placees).reversed())
            .thenComparingLong(BilanPlanning::total);

    public static BilanPlanning de(ProblemePlanning probleme, ResultatPlanning resultat,
            VerificateurContraintes verificateur, Poids poids) {
        Penalites penalites = ScoreSouple.calculer(probleme, resultat);
        return new BilanPlanning(verificateur.violations(probleme, resultat).size(), resultat.placements().size(),
                penalites, penalites.total(poids));
    }

    /** Vrai si ce planning est au moins aussi bon que l'autre, selon {@link #DU_MEILLEUR}. */
    public boolean auMoinsAussiBonQue(BilanPlanning autre) {
        return DU_MEILLEUR.compare(this, autre) <= 0;
    }
}
