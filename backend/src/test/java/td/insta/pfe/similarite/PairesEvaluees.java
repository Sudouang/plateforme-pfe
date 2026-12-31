package td.insta.pfe.similarite;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import td.insta.pfe.commun.Textes;

/**
 * Les 80 paires classées par l'étudiant (US-57), pour évaluer n'importe quelle {@link MesureSimilarite} de la
 * même façon : seuil choisi sur la première moitié, puis mesure sur la seconde. Règle complète dans
 * {@code src/test/resources/similarite/LISEZMOI.md}.
 */
final class PairesEvaluees {

    /** Une paire, son origine, la réponse de l'étudiant et le score calculé. */
    record Paire(int numero, String origine, TexteSujet a, TexteSujet b, boolean tropProches, String remarque,
            double score) {

        boolean memeTitre() {
            return Textes.normaliser(a.titre()).equals(Textes.normaliser(b.titre()));
        }
    }

    /** Les quatre nombres d'une évaluation. */
    record Bilan(int trouves, int manques, int faussesAlertes, int laissees) {

        static Bilan de(List<Paire> paires, Predicate<Paire> alerte) {
            int[] n = new int[4];
            for (Paire p : paires) {
                boolean signalee = alerte.test(p);
                if (p.tropProches()) {
                    n[signalee ? 0 : 1]++;
                } else {
                    n[signalee ? 2 : 3]++;
                }
            }
            return new Bilan(n[0], n[1], n[2], n[3]);
        }

        double precision() {
            return part(trouves, trouves + faussesAlertes);
        }

        double rappel() {
            return part(trouves, trouves + manques);
        }

        double f1() {
            return part(2 * trouves, 2 * trouves + faussesAlertes + manques);
        }

        private static double part(int nombre, int total) {
            return total == 0 ? 0 : (double) nombre / total;
        }
    }

    private PairesEvaluees() {
    }

    /** Les 40 paires d'une moitié ; seuls les sujets de cette moitié servent de référence. */
    static List<Paire> moitie(int numero, MesureSimilarite mesure) {
        Map<String, TexteSujet> sujets = new HashMap<>();
        lire("sujets.csv").forEach(l -> sujets.put(l.get(0), new TexteSujet(l.get(0), l.get(1), l.get(2), l.get(3))));
        Map<String, List<String>> reponses = new HashMap<>();
        lire("classement.csv").forEach(l -> reponses.put(l.get(0), l));
        Map<String, String> origines = new HashMap<>();
        lire("cle.csv").stream().filter(l -> l.get(1).equals(String.valueOf(numero)))
                .forEach(l -> origines.put(l.get(0), l.get(2)));

        List<List<String>> paires = lire("paires.csv").stream().filter(l -> origines.containsKey(l.get(0))).toList();
        Set<TexteSujet> references = new HashSet<>();
        paires.forEach(l -> references.addAll(List.of(sujets.get(l.get(1)), sujets.get(l.get(2)))));
        MesureSimilarite.Index index = mesure.indexer(List.copyOf(references));
        return paires.stream().map(l -> {
            TexteSujet a = sujets.get(l.get(1));
            TexteSujet b = sujets.get(l.get(2));
            List<String> reponse = reponses.get(l.get(0));
            double score = index.comparer(a).stream().filter(r -> r.reference().equals(b)).findFirst().orElseThrow()
                    .score();
            return new Paire(Integer.parseInt(l.get(0)), origines.get(l.get(0)), a, b, "oui".equals(reponse.get(1)),
                    reponse.get(2), score);
        }).toList();
    }

    /** Le seuil, en pour cent, au meilleur F1 ; le plus bas à égalité. */
    static int meilleurSeuil(List<Paire> paires) {
        int meilleur = 1;
        for (int seuil = 2; seuil < 100; seuil++) {
            if (auSeuil(paires, seuil).f1() > auSeuil(paires, meilleur).f1()) {
                meilleur = seuil;
            }
        }
        return meilleur;
    }

    static Bilan auSeuil(List<Paire> paires, int pourCent) {
        return Bilan.de(paires, p -> p.score() >= pourCent / 100.0);
    }

    /** Lignes d'un CSV séparé par des points-virgules, sans son en-tête. */
    private static List<List<String>> lire(String fichier) {
        try (InputStream flux = PairesEvaluees.class.getResourceAsStream("/similarite/" + fichier)) {
            return new String(flux.readAllBytes(), StandardCharsets.UTF_8).lines().skip(1)
                    .map(PairesEvaluees::champs).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> champs(String ligne) {
        List<String> champs = new ArrayList<>();
        StringBuilder champ = new StringBuilder();
        boolean entreGuillemets = false;
        for (int i = 0; i < ligne.length(); i++) {
            char c = ligne.charAt(i);
            if (c == '"' && entreGuillemets && i + 1 < ligne.length() && ligne.charAt(i + 1) == '"') {
                champ.append(c);
                i++;
            } else if (c == '"') {
                entreGuillemets = !entreGuillemets;
            } else if (c == ';' && !entreGuillemets) {
                champs.add(champ.toString());
                champ.setLength(0);
            } else {
                champ.append(c);
            }
        }
        champs.add(champ.toString());
        return champs;
    }
}
