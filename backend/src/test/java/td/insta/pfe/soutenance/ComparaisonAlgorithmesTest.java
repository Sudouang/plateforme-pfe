package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import td.insta.pfe.soutenance.ScoreSouple.Penalites;

/**
 * Comparaison mesurée du glouton et de Timefold (US-47), faite en local et jamais dans la CI. Pour
 * chacune des tailles 20, 50 et 100, cinq jeux fictifs (graines de jeu 42 à 46) ; en complément, le
 * jeu difficile ({@link JeuxPlanning}). Le glouton, déterministe, est chronométré cinq fois par jeu.
 * Timefold est lancé avec trois graines (1 à 3) et quatre réglages : 5, 10 et 25 s pour le solveur
 * seul, par {@link SolveurTimefold#resoudre(ProblemePlanning, TerminationConfig)}, puis le réglage de
 * production, dont les 25 s comprennent le glouton et qui s'arrête après 10 s sans amélioration.
 *
 * <p>Les mesures sont faites dans un ordre mélangé par une graine d'ordre, écrite dans le CSV, pour
 * que la chaleur du processeur ne pénalise pas toujours le même réglage. Chaque instance de Timefold
 * est préparée par {@link SolveurTimefold#echauffer()} avant toute mesure, et une chauffe de la JVM,
 * marquée « chauffe » dans le CSV, précède les mesures de chaque session. Chaque ligne est écrite
 * tout de suite ; une mesure coupée reprend sans refaire les lignes déjà écrites
 * ({@link FichierMesures}). Commande : {@code docs/mesures/mesurer.sh}.
 *
 * <ul>
 * <li>{@code -Dcomparaison.sortie} : le CSV (par défaut {@code ../docs/mesures/comparaison-algorithmes.csv})
 * <li>{@code -Dcomparaison.ordre} : la graine d'ordre (47 par défaut ; celle du fichier à la reprise)
 * <li>{@code -Dcomparaison.max} : au plus ce nombre de mesures dans cette session (pour un essai court)
 * </ul>
 */
@EnabledIfSystemProperty(named = "comparaison", matches = "true")
class ComparaisonAlgorithmesTest {

    static final List<String> COLONNES = List.of("phase", "ordre", "taille", "jeu", "graine_jeu", "reglage",
            "graine_timefold", "repetition", "soutenances", "placees", "violations", "c07", "c08", "c09", "c10",
            "total", "plancher_c07", "identique_glouton", "duree_ms");
    static final List<String> CLE = List.of("phase", "taille", "graine_jeu", "reglage", "graine_timefold",
            "repetition");
    static final List<String> TAILLES = List.of("20", "50", "100");
    static final List<Long> GRAINES_JEU = List.of(42L, 43L, 44L, 45L, 46L);
    static final List<Long> GRAINES_TIMEFOLD = List.of(1L, 2L, 3L);
    static final int REPETITIONS_GLOUTON = 5;
    /** Réglages de Timefold : limite du solveur seul en secondes, ou 0 pour le réglage de production. */
    static final Map<String, Integer> REGLAGES = reglages();
    private static final long GRAINE_CHAUFFE = 99;

    private final CompositionJury composition = new CompositionJury();
    private final AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
    private final VerificateurContraintes verificateur = new VerificateurContraintes(composition);
    private final Map<String, ProblemePlanning> problemes = new HashMap<>();
    private final Map<String, ResultatPlanning> resultatsGlouton = new HashMap<>();

    private static Map<String, Integer> reglages() {
        Map<String, Integer> r = new LinkedHashMap<>();
        r.put("timefold-5s", 5);
        r.put("timefold-10s", 10);
        r.put("timefold-25s", 25);
        r.put("production", 0);
        return Collections.unmodifiableMap(r);
    }

    /** Une mesure à faire ; {@code graineTimefold} vaut 0 pour le glouton. */
    record Mesure(String taille, int jeu, long graineJeu, String reglage, long graineTimefold, int repetition) {

        List<String> cle() {
            return List.of("mesure", taille, String.valueOf(graineJeu), reglage, String.valueOf(graineTimefold),
                    String.valueOf(repetition));
        }
    }

    /** Toutes les mesures, dans un ordre mélangé par la graine d'ordre. */
    static List<Mesure> plan(long graineOrdre) {
        List<Mesure> plan = new ArrayList<>();
        for (String taille : TAILLES) {
            for (int j = 0; j < GRAINES_JEU.size(); j++) {
                ajouter(plan, taille, j + 1, GRAINES_JEU.get(j));
            }
        }
        ajouter(plan, "difficile", 1, JeuxPlanning.GRAINE);
        Collections.shuffle(plan, new Random(graineOrdre));
        return plan;
    }

    private static void ajouter(List<Mesure> plan, String taille, int jeu, long graineJeu) {
        for (int r = 1; r <= REPETITIONS_GLOUTON; r++) {
            plan.add(new Mesure(taille, jeu, graineJeu, "glouton", 0, r));
        }
        for (long g : GRAINES_TIMEFOLD) {
            REGLAGES.keySet().forEach(reglage -> plan.add(new Mesure(taille, jeu, graineJeu, reglage, g, 1)));
        }
    }

    @Test
    void comparerLeGloutonEtTimefold() throws IOException {
        Path sortie = Path.of(System.getProperty("comparaison.sortie", "../docs/mesures/comparaison-algorithmes.csv"));
        FichierMesures fichier = new FichierMesures(sortie, COLONNES, CLE);
        long graineOrdre = graineOrdre(fichier);
        int max = Integer.parseInt(System.getProperty("comparaison.max", "0"));
        List<Mesure> plan = plan(graineOrdre);

        Map<Long, SolveurTimefold> solveurs = new LinkedHashMap<>();
        for (long g : GRAINES_TIMEFOLD) {
            SolveurTimefold s = new SolveurTimefold(glouton, verificateur, 1, 2, 4, 1, 25, 10, g);
            s.echauffer();
            solveurs.put(g, s);
        }
        fichier.commencer(conditions(graineOrdre, plan.size()));
        chauffer(fichier, solveurs);

        int faites = 0;
        for (int i = 0; i < plan.size() && (max == 0 || faites < max); i++) {
            Mesure m = plan.get(i);
            if (!fichier.faite(m.cle())) {
                mesurer(fichier, "mesure", i + 1, m, solveurs);
                faites++;
            }
        }
        long total = plan.stream().filter(m -> fichier.faite(m.cle())).count();
        System.out.printf("US-47 : %d mesure(s) faite(s) dans la session %d, %d sur %d au total.%n", faites,
                fichier.session(), total, plan.size());
        if (max == 0) {
            assertThat(total).as("toutes les mesures du plan sont écrites").isEqualTo(plan.size());
        } else {
            assertThat(faites).isLessThanOrEqualTo(max);
        }
    }

    /** Chauffe de la JVM, refaite à chaque session et exclue des résultats. */
    private void chauffer(FichierMesures fichier, Map<Long, SolveurTimefold> solveurs) {
        for (int r = 1; r <= 3; r++) {
            mesurer(fichier, "chauffe", 0, new Mesure("50", 0, GRAINE_CHAUFFE, "glouton", 0, r), solveurs);
        }
        for (long g : solveurs.keySet()) {
            mesurer(fichier, "chauffe", 0, new Mesure("50", 0, GRAINE_CHAUFFE, "timefold-5s", g, 1), solveurs);
        }
    }

    private void mesurer(FichierMesures fichier, String phase, int ordre, Mesure m,
            Map<Long, SolveurTimefold> solveurs) {
        ProblemePlanning probleme = probleme(m.taille(), m.graineJeu());
        ResultatPlanning resultat;
        if ("glouton".equals(m.reglage())) {
            resultat = glouton.resoudre(probleme);
        } else {
            SolveurTimefold solveur = solveurs.get(m.graineTimefold());
            int secondes = REGLAGES.get(m.reglage());
            resultat = secondes == 0 ? solveur.resoudre(probleme)
                    : solveur.resoudre(probleme, new TerminationConfig().withSpentLimit(Duration.ofSeconds(secondes)));
        }
        ResultatPlanning depart = resultatsGlouton.computeIfAbsent(m.taille() + "|" + m.graineJeu(),
                k -> glouton.resoudre(probleme));
        BilanPlanning bilan = BilanPlanning.de(probleme, resultat, verificateur, ScoreSouple.Poids.DEFAUT);
        Penalites p = bilan.penalites();
        fichier.ecrire(List.of(phase, String.valueOf(ordre), m.taille(), String.valueOf(m.jeu()),
                String.valueOf(m.graineJeu()), m.reglage(), String.valueOf(m.graineTimefold()),
                String.valueOf(m.repetition()), String.valueOf(probleme.projets().size()),
                String.valueOf(bilan.placees()), String.valueOf(bilan.violations()), String.valueOf(p.equilibre()),
                String.valueOf(p.trous()), String.valueOf(p.specialite()), String.valueOf(p.salles()),
                String.valueOf(bilan.total()), String.valueOf(PlancherEquilibre.plancher(probleme, resultat)),
                String.valueOf(resultat.placements().equals(depart.placements())), String.valueOf(resultat.dureeMs())));
    }

    private ProblemePlanning probleme(String taille, long graineJeu) {
        return problemes.computeIfAbsent(taille + "|" + graineJeu, k -> "difficile".equals(taille)
                ? JeuxPlanning.jeu(JeuxPlanning.TAILLE_DIFFICILE, graineJeu, true)
                : JeuxPlanning.jeu(Integer.parseInt(taille), graineJeu, false));
    }

    /** La graine d'ordre du fichier à la reprise, sinon celle de la commande (47 par défaut). */
    private static long graineOrdre(FichierMesures fichier) {
        for (String ligne : fichier.conditions()) {
            int i = ligne.indexOf("graine d'ordre ");
            if (i >= 0) {
                return Long.parseLong(ligne.substring(i + "graine d'ordre ".length()).split(" ", 2)[0]);
            }
        }
        return Long.parseLong(System.getProperty("comparaison.ordre", "47"));
    }

    /** Ce qu'il faut pour refaire la mesure : machine, versions, paramètres et graines. */
    private static List<String> conditions(long graineOrdre, int mesures) {
        Runtime jvm = Runtime.getRuntime();
        return List.of("début " + OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS),
                "commit " + System.getProperty("commit", "inconnu"),
                "processeur " + champ("/proc/cpuinfo", "model name"),
                jvm.availableProcessors() + " fils", "mémoire " + champ("/proc/meminfo", "MemTotal"),
                "JVM -Xmx " + jvm.maxMemory() / (1024 * 1024) + " Mo",
                System.getProperty("os.name") + " " + System.getProperty("os.version"),
                "Java " + System.getProperty("java.version") + " (" + System.getProperty("java.vm.name") + ")",
                "Timefold " + SolverFactory.class.getPackage().getImplementationVersion() + " NO_ASSERT un fil",
                "secteur " + premiereLigne("/sys/class/power_supply/AC/online"),
                "poids C-07 à C-10 1 2 4 1 (H-20)", "graine d'ordre " + graineOrdre + " ",
                "graines de jeu " + GRAINES_JEU + " difficile " + JeuxPlanning.GRAINE,
                "graines Timefold " + GRAINES_TIMEFOLD, "réglages " + REGLAGES.keySet(),
                "glouton chronométré " + REPETITIONS_GLOUTON + " fois", mesures + " mesures prévues");
    }

    private static String champ(String fichier, String nom) {
        try {
            return Files.readAllLines(Path.of(fichier), StandardCharsets.UTF_8).stream()
                    .filter(l -> l.startsWith(nom)).map(l -> l.substring(l.indexOf(':') + 1).trim()
                            .replaceAll("\\s+", " "))
                    .findFirst().orElse("inconnu");
        } catch (IOException e) {
            return "inconnu";
        }
    }

    private static String premiereLigne(String fichier) {
        try {
            return Files.readAllLines(Path.of(fichier), StandardCharsets.UTF_8).stream().findFirst().orElse("inconnu");
        } catch (IOException e) {
            return "inconnu";
        }
    }
}
