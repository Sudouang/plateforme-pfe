package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Calcul de la note finale d'une soutenance (US-51). Le poids de chaque critère vient de la grille, les
 * jurés comptent à parts égales (H-35), et le résultat est arrondi une seule fois, à la fin, au centième,
 * la moitié vers le haut (H-36). Tout reste en {@link BigDecimal} : aucun arrondi caché avant la fin.
 */
final class NoteFinale {

    private static final int DECIMALES = 2;
    /** Diviser par 100 déplace seulement la virgule : le résultat reste exact. */
    private static final int DECALAGE_POURCENT = 2;

    private NoteFinale() {
    }

    /**
     * @param ponderations en pourcentage, dans l'ordre des critères ; leur somme fait 100 (US-49)
     * @param notesParJure pour chaque juré, ses notes dans le même ordre ; {@code null} si une note manque
     * @return la note sur 20, ou {@code null} tant qu'une seule note manque : une case vide n'est pas un zéro
     */
    static BigDecimal calculer(List<Integer> ponderations, List<List<BigDecimal>> notesParJure) {
        if (ponderations.isEmpty() || notesParJure.isEmpty() || !notesParJure.stream().allMatch(NoteFinale::complet)) {
            return null;
        }
        BigDecimal somme = notesParJure.stream().map(notes -> sommePonderee(ponderations, notes))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // Une seule division, celle qui arrondit : la moyenne de chaque juré n'est jamais arrondie avant.
        BigDecimal diviseur = BigDecimal.valueOf(notesParJure.size()).scaleByPowerOfTen(DECALAGE_POURCENT);
        return somme.divide(diviseur, DECIMALES, RoundingMode.HALF_UP);
    }

    /** La moyenne exacte d'un juré, avec toutes ses décimales, ou {@code null} s'il n'a pas tout noté. */
    static BigDecimal moyenne(List<Integer> ponderations, List<BigDecimal> notes) {
        return complet(notes) ? sommePonderee(ponderations, notes).movePointLeft(DECALAGE_POURCENT) : null;
    }

    /**
     * La moyenne du jury pour un critère, arrondie au centième pour l'affichage (US-53). Elle n'entre jamais
     * dans la note finale, qui part toujours des notes exactes.
     */
    static BigDecimal moyenneCritere(List<BigDecimal> notesDuJury) {
        BigDecimal somme = notesDuJury.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return somme.divide(BigDecimal.valueOf(notesDuJury.size()), DECIMALES, RoundingMode.HALF_UP);
    }

    private static boolean complet(List<BigDecimal> notes) {
        return notes.stream().allMatch(Objects::nonNull);
    }

    private static BigDecimal sommePonderee(List<Integer> ponderations, List<BigDecimal> notes) {
        BigDecimal somme = BigDecimal.ZERO;
        for (int i = 0; i < ponderations.size(); i++) {
            somme = somme.add(notes.get(i).multiply(BigDecimal.valueOf(ponderations.get(i))));
        }
        return somme;
    }
}
