package td.insta.pfe.similarite;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Des sujets fictifs fabriqués en série, pour essayer le calcul avec une base plus ou moins remplie (US-57). */
final class CorpusEssai {

    private static final String[] ACTIONS = { "Gestion", "Suivi", "Analyse", "Supervision", "Automatisation",
            "Planification", "Simulation", "Sécurisation" };
    private static final String[] OBJETS = { "du parc automobile", "des consultations médicales", "du trafic réseau",
            "de la paie", "des cultures maraîchères", "du bétail", "des coupures électriques", "de la cantine",
            "des archives", "des matchs de football", "du courrier", "des emprunts bancaires", "de la météo",
            "des colis", "des taxis", "de la radio locale", "du tri des déchets", "des examens", "des musées",
            "de la pêche" };
    private static final String[] LIEUX = { "dans une mairie", "dans un lycée", "pour une coopérative",
            "dans une clinique", "pour une association", "dans une entreprise", "pour un ministère", "au marché" };
    private static final String[] COMPLEMENTS = { "avec un système d'alerte par SMS", "avec une carte interactive",
            "à partir de fichiers importés", "avec des statistiques mensuelles", "avec des capteurs",
            "avec un historique complet", "avec une signature électronique", "avec un mode hors connexion" };

    private CorpusEssai() {
    }

    static List<TexteSujet> sujets(int nombre) {
        Random hasard = new Random(57);
        List<TexteSujet> sujets = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            String objet = tirer(OBJETS, hasard);
            sujets.add(new TexteSujet("corpus:" + i, tirer(ACTIONS, hasard) + " " + objet + " " + tirer(LIEUX, hasard),
                    "Développer une application web de " + tirer(ACTIONS, hasard) + " " + objet + " "
                            + tirer(COMPLEMENTS, hasard) + ". Le système aide les utilisateurs à gérer leurs données.",
                    "Analyser les besoins, concevoir la base de données, réaliser une interface "
                            + tirer(COMPLEMENTS, hasard)));
        }
        return sujets;
    }

    private static String tirer(String[] mots, Random hasard) {
        return mots[hasard.nextInt(mots.length)];
    }
}
