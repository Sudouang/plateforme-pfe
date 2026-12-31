package td.insta.pfe.similarite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import td.insta.pfe.commun.Textes;

/**
 * Découpe un texte français en mots comparables (US-57) : sans accents, sans mots vides, et ramenés à une
 * racine approchée, pour que « réseaux » et « réseau », ou « détecter » et « détection », soient le même mot.
 */
final class MotsFrancais {

    /** Un mot tel qu'il est écrit, et la racine qui sert à comparer. */
    record Mot(String ecrit, String racine) {
    }

    /** Terminaisons retirées, les plus longues d'abord. */
    private static final List<String> TERMINAISONS = List.of("ation", "atrice", "ateur", "euse", "eur", "ion",
            "ee", "er", "e");

    /** Une racine plus courte confondrait des mots sans rapport ; « e » seul est plus trompeur (port, porte). */
    private static final int RACINE_MIN = 4;
    private static final int RACINE_MIN_SANS_E = 5;

    /** Ne disent rien du sujet : ils sont retirés. */
    private static final Set<String> VIDES = mots("""
            ai ainsi alors apres au aucun aucune aussi autre autres aux avant avec avoir beaucoup bien car ce ceci
            cela celle celles celui cependant ces cet cette ceux chaque chez comme comment contre dans de depuis des
            deux dont du durant elle elles en encore ensuite entre est et etaient etait etant etre eux fait faire
            faut fois font grace hors ici il ils je jusqu la le les leur leurs lors lorsque lui mais me meme memes
            mes moins mon ne ni nos notre nous on ont or ou par parmi pas pendant peu peut peuvent plus plusieurs
            pour pourra pourquoi pouvoir puis quand que quel quelle quelles quels quelque quelques qui quoi sa sans
            se selon sera seront ses si soit son sont sous souvent sur ta tel telle telles tels tous tout toute
            toutes tres trop un une vers via vos votre vous""");

    /**
     * Reviennent dans beaucoup de sujets de PFE, quel que soit leur objet : ils comptent peu, même quand la
     * base contient trop peu de sujets pour s'en apercevoir seule.
     */
    private static final Set<String> COURANTS = racines("""
            abeche acces actuel administrateur afficher aide ajouter ameliorer amelioration analyse application
            assurer automatique automatiser base besoin centraliser concevoir conception consulter creer creation
            deploiement deployer developpement developper different donnee efficace enregistrer ensemble etablir
            etude etudier etudiant evaluer existant faciliter fonctionnalite garantir generer gerer gestion
            implementer information informatique insta installer integrer interface internet local logiciel
            manuel mettre mise mobile module moyen nouveau numerique objectif offrir optimiser outil papier
            permettre place plateforme possible prendre presenter principal probleme processus produire projet
            proposer propre rapide realiser realisation rechercher reduire rendre responsable resultat securise
            service simple site solution suivi suivre systeme tableau tache tchad temps tester traitement traiter
            travail utilisateur utiliser utilisation web""");

    private MotsFrancais() {
    }

    /** Les mots utiles du texte, dans l'ordre, avec leurs répétitions. */
    static List<Mot> lire(String texte) {
        List<Mot> mots = new ArrayList<>();
        String net = sansAccents(texte);
        int debut = -1;
        for (int i = 0; i <= net.length(); i++) {
            boolean dansUnMot = i < net.length() && Character.isLetterOrDigit(net.charAt(i));
            if (dansUnMot && debut < 0) {
                debut = i;
            } else if (!dansUnMot && debut >= 0) {
                String mot = net.substring(debut, i);
                if (estUtile(mot)) {
                    mots.add(new Mot(mot, racine(mot)));
                }
                debut = -1;
            }
        }
        return mots;
    }

    /** Les ligatures ne sont pas des accents : la normalisation les laisse. */
    static String sansAccents(String texte) {
        return Textes.normaliser(texte).replace("œ", "oe").replace("æ", "ae");
    }

    static boolean estCourant(String racine) {
        return COURANTS.contains(racine);
    }

    /** Les lettres isolées (« l' », « d' ») et les nombres ne disent rien du sujet. */
    private static boolean estUtile(String mot) {
        return mot.length() > 1 && !VIDES.contains(mot) && !mot.chars().allMatch(Character::isDigit);
    }

    static String racine(String mot) {
        String singulier = singulier(mot);
        for (String fin : TERMINAISONS) {
            int min = "e".equals(fin) ? RACINE_MIN_SANS_E : RACINE_MIN;
            if (singulier.endsWith(fin) && singulier.length() - fin.length() >= min) {
                return singulier.substring(0, singulier.length() - fin.length());
            }
        }
        return singulier;
    }

    private static String singulier(String mot) {
        int n = mot.length();
        if (n > 5 && mot.endsWith("aux") && !mot.endsWith("eaux")) {
            return mot.substring(0, n - 2) + "l";
        }
        boolean pluriel = n > 3 && (mot.endsWith("s") || mot.endsWith("x")) && !mot.endsWith("ss");
        return pluriel ? mot.substring(0, n - 1) : mot;
    }

    private static Set<String> mots(String liste) {
        return Set.copyOf(Arrays.asList(liste.split("\\s+")));
    }

    private static Set<String> racines(String liste) {
        Set<String> racines = new HashSet<>();
        for (String mot : liste.split("\\s+")) {
            racines.add(racine(mot));
        }
        return Set.copyOf(racines);
    }
}
