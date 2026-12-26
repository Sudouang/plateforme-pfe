package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import td.insta.pfe.commun.Textes;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.Preferences;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;

/**
 * Jeux fictifs et reproductibles de l'US-42 (cahier des charges, 6.4) : 12 enseignants, 4 salles,
 * une semaine de créneaux de 45 min avec pause de 12 h à 13 h, des domaines et des spécialités, et
 * 8 soutenances d'une autre filière déjà placées (H-18). Le jeu difficile n'offre à chaque enseignant
 * que 2 demi-journées sur 10 : le glouton n'y place pas tout.
 */
final class JeuxPlanning {

    static final LocalDate LUNDI = LocalDate.of(2026, 6, 15);
    static final long GRAINE = 42;
    static final int TAILLE_DIFFICILE = 50;
    private static final List<String> DOMAINES = List.of("Réseaux", "Génie logiciel", "Bases de données",
            "Sécurité informatique", "Télécommunications");
    private static final Personne EXTERNE = new Personne(99, "Encadrant externe");

    private JeuxPlanning() {
    }

    /** Enseignants du jeu « hors-liste » absents de la liste des jurés autorisés (US-75). */
    static final Set<Long> HORS_LISTE = Set.of(11L, 12L);

    /**
     * Un des quatre jeux du rapport : « 20 », « 50 », « 100 » ou « difficile » ; ou « hors-liste », le
     * jeu de 20 où deux enseignants encadrent des projets sans être jurés autorisés (US-75).
     */
    static ProblemePlanning jeu(String nom) {
        return switch (nom) {
            case "difficile" -> jeu(TAILLE_DIFFICILE, GRAINE, true);
            case "hors-liste" -> horsListe(jeu(20, GRAINE, false));
            default -> jeu(Integer.parseInt(nom), GRAINE, false);
        };
    }

    /** Le même problème, sans les enseignants {@link #HORS_LISTE} parmi les jurés autorisés. */
    private static ProblemePlanning horsListe(ProblemePlanning p) {
        return new ProblemePlanning(p.projets(), p.creneaux(), p.salles(),
                p.jures().stream().filter(j -> !HORS_LISTE.contains(j.id())).toList(), p.disponibilites(),
                p.occupations(), p.preferences());
    }

    static ProblemePlanning jeu(int soutenances, long graine, boolean difficile) {
        Random hasard = new Random(graine);
        List<Personne> enseignants = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            enseignants.add(new Personne(i, "Enseignant " + (char) ('A' + i - 1)));
        }
        Reglages semaine = new Reglages(LUNDI, LUNDI.plusDays(4), LocalTime.of(8, 0), LocalTime.of(17, 0), 45,
                Set.of(DayOfWeek.values()), LocalTime.of(12, 0), LocalTime.of(13, 0));
        List<CreneauPlanning> creneaux = new ArrayList<>();
        long id = 1000;
        for (Plage p : semaine.creneaux()) {
            creneaux.add(new CreneauPlanning(id++, p));
        }
        Map<Long, List<Plage>> dispos = new HashMap<>();
        Map<Long, Set<String>> specialites = new HashMap<>();
        for (Personne e : enseignants) {
            dispos.put(e.id(), difficile ? deuxDemiJournees(hasard) : quatreJours(hasard));
            Set<String> siennes = new HashSet<>();
            siennes.add(Textes.normaliser(DOMAINES.get(hasard.nextInt(DOMAINES.size()))));
            siennes.add(Textes.normaliser(DOMAINES.get(hasard.nextInt(DOMAINES.size()))));
            specialites.put(e.id(), siennes);
        }
        List<ProjetAPlacer> projets = new ArrayList<>();
        for (int i = 1; i <= soutenances; i++) {
            String domaine = DOMAINES.get(hasard.nextInt(DOMAINES.size()));
            projets.add(i % 10 == 0 ? new ProjetAPlacer(i, EXTERNE, false, domaine)
                    : new ProjetAPlacer(i, enseignants.get(hasard.nextInt(enseignants.size())), true, domaine));
        }
        List<SallePlanning> salles = List.of(new SallePlanning(100, "Salle A"), new SallePlanning(101, "Salle B"),
                new SallePlanning(102, "Salle C"), new SallePlanning(103, "Amphithéâtre"));
        List<Occupation> autreFiliere = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Plage plage = creneaux.get(hasard.nextInt(creneaux.size())).plage();
            Set<Long> jury = new HashSet<>();
            while (jury.size() < 3) {
                jury.add(enseignants.get(hasard.nextInt(enseignants.size())).id());
            }
            autreFiliere.add(new Occupation(plage, salles.get(hasard.nextInt(salles.size())).id(), jury));
        }
        return new ProblemePlanning(projets, creneaux, salles, enseignants, dispos, autreFiliere,
                new Preferences(specialites, LocalTime.of(12, 0), LocalTime.of(13, 0)));
    }

    /** Jeu courant : chaque jour, disponible toute la journée avec une chance sur 5 d'être absent. */
    private static List<Plage> quatreJours(Random hasard) {
        List<Plage> plages = new ArrayList<>();
        for (int jour = 0; jour < 5; jour++) {
            if (hasard.nextInt(5) > 0) {
                plages.add(new Plage(LUNDI.plusDays(jour), LocalTime.of(8, 0), LocalTime.of(17, 0)));
            }
        }
        return plages;
    }

    /** Jeu difficile : deux demi-journées tirées parmi les dix de la semaine. */
    private static List<Plage> deuxDemiJournees(Random hasard) {
        List<Integer> demi = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9));
        List<Plage> plages = new ArrayList<>();
        for (int k = 0; k < 2; k++) {
            int d = demi.remove(hasard.nextInt(demi.size()));
            LocalDate jour = LUNDI.plusDays(d / 2);
            plages.add(d % 2 == 0 ? new Plage(jour, LocalTime.of(8, 0), LocalTime.of(12, 0))
                    : new Plage(jour, LocalTime.of(13, 0), LocalTime.of(17, 0)));
        }
        return plages;
    }
}
