package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Affectation par ordre de mérite (BF-08, US-23). Les groupes passent du mieux classé au moins
 * bien classé ; chacun reçoit le premier de ses vœux encore libre dont l'encadrant a une place.
 * Un sujet ne revient qu'à un groupe. Les ex aequo sont départagés par un tirage au sort : une clé
 * tirée de la graine et du groupe, si bien qu'une même graine rejoue le même résultat.
 *
 * <p>Sans état ni accès à la base : le service lui fournit les données et enregistre le résultat.
 */
final class AlgorithmeAffectation {

    private AlgorithmeAffectation() {
    }

    /** Un groupe qui a classé des sujets ; {@code moyenne} : celle de ses membres. */
    record Candidat(Long groupeId, BigDecimal moyenne, List<Long> voeux) {
    }

    /**
     * Sujets que l'on peut encore attribuer : ouverts à la filière et libres ailleurs.
     * {@code encadrants} : encadrant de chaque sujet limité par une capacité (absent = sans limite,
     * comme un sujet d'entreprise) ; {@code places} : places restantes de chaque encadrant.
     */
    record Offre(Set<Long> sujets, Map<Long, Long> encadrants, Map<Long, Integer> places) {
    }

    /** Résultat d'un groupe : son ordre de passage, et le sujet obtenu avec son rang dans ses vœux. */
    record Choix(Long groupeId, int ordre, BigDecimal moyenne, Long sujetId, Integer rangVoeu) {
    }

    static List<Choix> affecter(List<Candidat> candidats, Offre offre, long graine) {
        List<Candidat> ordre = new ArrayList<>(candidats);
        ordre.sort(Comparator.comparing(Candidat::moyenne, Comparator.reverseOrder())
                .thenComparingLong(c -> tirage(graine, c.groupeId()))
                .thenComparing(Candidat::groupeId));
        Set<Long> pris = new HashSet<>();
        Map<Long, Integer> places = new HashMap<>(offre.places());
        List<Choix> resultat = new ArrayList<>(ordre.size());
        for (int i = 0; i < ordre.size(); i++) {
            Candidat c = ordre.get(i);
            Long obtenu = null;
            Integer rang = null;
            for (int r = 0; r < c.voeux().size() && obtenu == null; r++) {
                Long sujet = c.voeux().get(r);
                Long encadrant = offre.encadrants().get(sujet);
                if (offre.sujets().contains(sujet) && !pris.contains(sujet)
                        && (encadrant == null || places.getOrDefault(encadrant, 0) > 0)) {
                    obtenu = sujet;
                    rang = r + 1;
                    pris.add(sujet);
                    if (encadrant != null) {
                        places.merge(encadrant, -1, Integer::sum);
                    }
                }
            }
            resultat.add(new Choix(c.groupeId(), i + 1, c.moyenne(), obtenu, rang));
        }
        return resultat;
    }

    /** Clé de tirage au sort (mélange SplitMix64) : uniforme, et la même pour une même graine. */
    static long tirage(long graine, long groupeId) {
        long z = graine + groupeId * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
