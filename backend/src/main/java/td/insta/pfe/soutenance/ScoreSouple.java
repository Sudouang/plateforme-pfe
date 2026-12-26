package td.insta.pfe.soutenance;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import td.insta.pfe.commun.Textes;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * Contraintes souples C-07 à C-10 (cahier des charges, 6.3), calculées de la même façon pour le
 * glouton et pour Timefold (US-42) : le solveur appelle les mêmes fonctions que {@link #calculer}, ce
 * qui permet de comparer honnêtement les deux algorithmes.
 *
 * <p>Les jurés viennent de tout l'INSTA (H-18) : C-07, C-08 et C-10 tiennent compte des soutenances
 * déjà placées dans les autres filières. Chaque pénalité est ce que le planning <em>ajoute</em> à
 * celles que ces soutenances causaient déjà, pour qu'un juré très pris ailleurs ne fausse pas le
 * total. Une soutenance non placée ne compte dans aucune contrainte souple.
 */
public final class ScoreSouple {

    private ScoreSouple() {
    }

    /**
     * Poids des contraintes souples (H-20, choix de l'étudiant, à confirmer auprès de l'INSTA).
     * Réglables par {@code app.planning.poids.*}.
     */
    public record Poids(int equilibre, int trous, int specialite, int salles) {

        public static final Poids DEFAUT = new Poids(1, 2, 4, 1);
    }

    /**
     * Valeur de chaque contrainte souple, avant pondération.
     *
     * @param equilibre C-07 : pour chaque juré, carré de son nombre total de jurys, moins la part
     *        déjà fixée par les autres filières
     * @param trous C-08 : créneaux libres entre deux jurys d'une même journée, pause de midi exclue ;
     *        négatif si les jurys du planning comblent des trous laissés par les autres filières
     * @param specialite C-09 : président ou rapporteur dont aucune spécialité n'est le domaine du sujet
     * @param salles C-10 : changements de salle entre deux jurys consécutifs d'une journée
     */
    public record Penalites(long equilibre, long trous, long specialite, long salles) {

        /** Pénalité totale pondérée : plus elle est basse, meilleur est le planning. */
        public long total(Poids poids) {
            return poids.equilibre() * equilibre + poids.trous() * trous + poids.specialite() * specialite
                    + poids.salles() * salles;
        }
    }

    /** Un jury où siège une personne : quand et dans quelle salle. */
    record Engagement(Plage plage, long salleId) {
    }

    /** Durée d'un créneau et pause de midi : ce qu'il faut pour compter les trous (C-08). */
    record Journee(int dureeMinutes, LocalTime pauseDebut, LocalTime pauseFin) {

        static Journee de(ProblemePlanning probleme) {
            int duree = probleme.creneaux().stream().findFirst()
                    .map(c -> (int) Duration.between(c.plage().debut(), c.plage().fin()).toMinutes()).orElse(0);
            return new Journee(duree, probleme.preferences().pauseDebut(), probleme.preferences().pauseFin());
        }
    }

    /** Les pénalités d'un résultat, quel que soit l'algorithme qui l'a produit. */
    public static Penalites calculer(ProblemePlanning probleme, ResultatPlanning resultat) {
        Map<Long, Plage> plages = probleme.creneaux().stream()
                .collect(Collectors.toMap(CreneauPlanning::id, CreneauPlanning::plage));
        Map<Long, ProjetAPlacer> projets = probleme.projets().stream()
                .collect(Collectors.toMap(ProjetAPlacer::id, p -> p));
        Map<Long, List<Engagement>> base = engagementsDesAutresFilieres(probleme.occupations());
        Map<Long, List<Engagement>> ajouts = new HashMap<>();
        long specialite = 0;
        for (Placement p : resultat.placements()) {
            Engagement e = new Engagement(plages.get(p.creneauId()), p.salleId());
            p.jury().values().forEach(membre -> ajouts.computeIfAbsent(membre.id(), k -> new ArrayList<>()).add(e));
            specialite += horsDomaine(projets.get(p.projetId()).domaine(), List.of(
                    probleme.preferences().specialitesDe(p.jury().get(RoleJury.PRESIDENT).id()),
                    probleme.preferences().specialitesDe(p.jury().get(RoleJury.RAPPORTEUR).id())));
        }
        Journee journee = Journee.de(probleme);
        long equilibre = 0;
        long trous = 0;
        long salles = 0;
        for (Map.Entry<Long, List<Engagement>> e : ajouts.entrySet()) {
            List<Engagement> avant = base.getOrDefault(e.getKey(), List.of());
            equilibre += equilibre(avant.size(), e.getValue().size());
            trous += trousAjoutes(avant, e.getValue(), journee);
            salles += changementsAjoutes(avant, e.getValue());
        }
        return new Penalites(equilibre, trous, specialite, salles);
    }

    /** Jurys de chaque personne dans les autres filières. */
    static Map<Long, List<Engagement>> engagementsDesAutresFilieres(List<Occupation> occupations) {
        Map<Long, List<Engagement>> base = new HashMap<>();
        for (Occupation o : occupations) {
            Engagement e = new Engagement(o.plage(), o.salleId());
            o.personnes().forEach(id -> base.computeIfAbsent(id, k -> new ArrayList<>()).add(e));
        }
        return base;
    }

    /**
     * C-07 : ce que coûtent {@code ajout} jurys à une personne qui en a déjà {@code base} ailleurs.
     * Avec le carré, un jury de plus coûte 2k + 1 à qui en a déjà k : la charge s'équilibre d'elle-même.
     */
    static long equilibre(long base, long ajout) {
        long total = base + ajout;
        return total * total - base * base;
    }

    /** C-08 : trous ajoutés par les jurys de ce planning aux journées de la personne. */
    static long trousAjoutes(List<Engagement> avant, List<Engagement> ajouts, Journee journee) {
        long total = 0;
        for (LocalDate jour : jours(ajouts)) {
            total += trous(du(jour, avant, ajouts), journee) - trous(du(jour, avant, List.of()), journee);
        }
        return total;
    }

    /** C-10 : changements de salle ajoutés par les jurys de ce planning. */
    static long changementsAjoutes(List<Engagement> avant, List<Engagement> ajouts) {
        long total = 0;
        for (LocalDate jour : jours(ajouts)) {
            total += changementsDeSalle(du(jour, avant, ajouts)) - changementsDeSalle(du(jour, avant, List.of()));
        }
        return total;
    }

    /**
     * Nombre de créneaux entiers libres entre deux jurys consécutifs de la journée. La pause de midi
     * n'en est pas un (US-42) ; un intervalle plus court qu'un créneau ne compte pas.
     */
    static long trous(List<Engagement> journee, Journee reglages) {
        if (reglages.dureeMinutes() <= 0) {
            return 0;
        }
        long trous = 0;
        for (int i = 1; i < journee.size(); i++) {
            LocalTime debut = journee.get(i - 1).plage().fin();
            LocalTime fin = journee.get(i).plage().debut();
            if (fin.isAfter(debut)) {
                long libre = Duration.between(debut, fin).toMinutes() - pause(debut, fin, reglages);
                trous += Math.max(0, libre) / reglages.dureeMinutes();
            }
        }
        return trous;
    }

    /** Nombre de fois où la personne change de salle entre deux jurys consécutifs de la journée. */
    static long changementsDeSalle(List<Engagement> journee) {
        long changements = 0;
        for (int i = 1; i < journee.size(); i++) {
            if (journee.get(i).salleId() != journee.get(i - 1).salleId()) {
                changements++;
            }
        }
        return changements;
    }

    /**
     * C-09 : membres dont aucune spécialité n'est égale au domaine, après {@link Textes#normaliser}.
     * « Supervision des réseaux » ne correspond donc pas à « Réseaux » (limite assumée). Un sujet
     * sans domaine ne compte pas ; un enseignant sans spécialité compte comme hors domaine, mais
     * reste choisissable : ce n'est qu'une pénalité.
     */
    static long horsDomaine(String domaine, Collection<Set<String>> specialitesDesMembres) {
        String cle = Textes.normaliser(domaine);
        if (cle.isEmpty()) {
            return 0;
        }
        return specialitesDesMembres.stream().filter(s -> !s.contains(cle)).count();
    }

    private static List<LocalDate> jours(List<Engagement> engagements) {
        return engagements.stream().map(e -> e.plage().date()).distinct().toList();
    }

    private static List<Engagement> du(LocalDate jour, List<Engagement> avant, List<Engagement> ajouts) {
        List<Engagement> journee = new ArrayList<>();
        avant.stream().filter(e -> e.plage().date().equals(jour)).forEach(journee::add);
        ajouts.stream().filter(e -> e.plage().date().equals(jour)).forEach(journee::add);
        journee.sort(Comparator.comparing((Engagement e) -> e.plage().debut()).thenComparing(e -> e.plage().fin())
                .thenComparingLong(Engagement::salleId));
        return journee;
    }

    private static long pause(LocalTime debut, LocalTime fin, Journee reglages) {
        if (reglages.pauseDebut() == null || reglages.pauseFin() == null) {
            return 0;
        }
        LocalTime a = debut.isAfter(reglages.pauseDebut()) ? debut : reglages.pauseDebut();
        LocalTime b = fin.isBefore(reglages.pauseFin()) ? fin : reglages.pauseFin();
        return b.isAfter(a) ? Duration.between(a, b).toMinutes() : 0;
    }
}
