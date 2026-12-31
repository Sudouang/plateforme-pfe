package td.insta.pfe.similarite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import td.insta.pfe.similarite.MotsFrancais.Mot;

/**
 * Ressemblance par mots pondérés (US-57) : TF-IDF et cosinus. Un mot compte d'autant plus qu'il est répété dans
 * le sujet et rare dans les autres ; le score est le cosinus de l'angle entre les deux listes de poids. C'est une
 * analyse de texte : deux sujets écrits avec des mots tout à fait différents ne sont pas rapprochés.
 *
 * <p>Avec peu de sujets de référence, la rareté mesurée ne veut rien dire : avec un seul sujet, tous ses mots
 * seraient aussi courants. On fait donc comme si {@value #SUJETS_SUPPOSES} sujets avaient déjà été lus, où les
 * {@linkplain MotsFrancais#estCourant mots courants des PFE} sont fréquents et les autres rares. Cette
 * supposition s'efface à mesure que la base se remplit, et un même seuil reste utilisable.
 */
@Component
public class MotsPonderes implements MesureSimilarite {

    /**
     * Seuil d'alerte conseillé pour cette mesure, en pour cent : le meilleur F1 sur les 40 premières paires
     * classées à la main ({@code src/test/resources/similarite/LISEZMOI.md}).
     */
    public static final int SEUIL_CONSEILLE = 9;

    /** Un mot du titre compte comme trois mots du texte. */
    private static final double POIDS_TITRE = 3;
    private static final int SUJETS_SUPPOSES = 50;
    /** Part des sujets supposés qui contiennent un mot courant, ou un autre mot. */
    private static final double PART_MOT_COURANT = 0.4;
    private static final double PART_AUTRE_MOT = 0.01;
    private static final int MOTS_MONTRES = 5;

    @Override
    public Index indexer(List<TexteSujet> references) {
        List<Frequences> lues = references.stream().map(Frequences::de).toList();
        Map<String, Integer> sujetsParMot = new HashMap<>();
        for (Frequences f : lues) {
            f.parRacine().keySet().forEach(racine -> sujetsParMot.merge(racine, 1, Integer::sum));
        }
        Rarete rarete = new Rarete(references.size(), sujetsParMot);
        List<Vecteur> vecteurs = lues.stream().map(f -> Vecteur.de(f, rarete)).toList();
        return sujet -> comparer(Vecteur.de(Frequences.de(sujet), rarete), vecteurs);
    }

    private static List<Ressemblance> comparer(Vecteur sujet, List<Vecteur> references) {
        return references.stream().filter(r -> !r.texte().cle().equals(sujet.texte().cle())).map(sujet::avec)
                .sorted(Comparator.comparingDouble(Ressemblance::score).reversed()).toList();
    }

    /** Combien de fois chaque racine apparaît dans un sujet, et un mot où elle est écrite. */
    private record Frequences(TexteSujet texte, Map<String, Double> parRacine, Map<String, String> ecrits) {

        static Frequences de(TexteSujet texte) {
            Frequences f = new Frequences(texte, new HashMap<>(), new HashMap<>());
            f.compter(texte.titre(), POIDS_TITRE);
            f.compter(texte.description(), 1);
            f.compter(texte.objectifs(), 1);
            return f;
        }

        private void compter(String partie, double poids) {
            for (Mot mot : MotsFrancais.lire(partie)) {
                parRacine.merge(mot.racine(), poids, Double::sum);
                ecrits.putIfAbsent(mot.racine(), mot.ecrit());
            }
        }
    }

    /** Le poids d'un mot selon le nombre de sujets qui le contiennent. */
    private record Rarete(int sujets, Map<String, Integer> sujetsParMot) {

        double de(String racine) {
            double part = MotsFrancais.estCourant(racine) ? PART_MOT_COURANT : PART_AUTRE_MOT;
            double avecLeMot = sujetsParMot.getOrDefault(racine, 0) + SUJETS_SUPPOSES * part;
            return Math.log((sujets + SUJETS_SUPPOSES + 1.0) / (avecLeMot + 1.0));
        }
    }

    /** Les poids des mots d'un sujet, ramenés à une longueur de 1. */
    private record Vecteur(TexteSujet texte, Map<String, Double> poids, Map<String, String> ecrits) {

        static Vecteur de(Frequences f, Rarete rarete) {
            Map<String, Double> poids = new HashMap<>();
            double carres = 0;
            for (Map.Entry<String, Double> e : f.parRacine().entrySet()) {
                double p = (1 + Math.log(e.getValue())) * rarete.de(e.getKey());
                poids.put(e.getKey(), p);
                carres += p * p;
            }
            double longueur = Math.sqrt(carres);
            poids.replaceAll((racine, p) -> p / longueur);
            return new Vecteur(f.texte(), poids, f.ecrits());
        }

        Ressemblance avec(Vecteur reference) {
            List<Map.Entry<String, Double>> communs = new ArrayList<>();
            double score = 0;
            for (Map.Entry<String, Double> e : poids.entrySet()) {
                Double autre = reference.poids().get(e.getKey());
                if (autre != null) {
                    double part = e.getValue() * autre;
                    communs.add(Map.entry(e.getKey(), part));
                    score += part;
                }
            }
            List<String> mots = communs.stream()
                    .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .limit(MOTS_MONTRES).map(e -> reference.ecrits().get(e.getKey())).toList();
            // Les arrondis peuvent dépasser 1 d'un rien.
            return new Ressemblance(reference.texte(), Math.min(1, score), mots);
        }
    }
}
