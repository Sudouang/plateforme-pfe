package td.insta.pfe.soutenance;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * Pourquoi une soutenance n'est pas placée (US-43, cahier des charges 6.5). Le diagnostic est fait
 * après le calcul, sur le planning final, quel que soit l'algorithme : le motif décrit donc le
 * brouillon enregistré, pas un état intermédiaire du glouton.
 *
 * <p>Chaque créneau de la période est testé dans l'ordre de {@link Blocage} : encadrant interne
 * disponible (C-05) puis libre dans les autres filières (C-03), une salle libre dans les autres
 * filières (C-04), assez de jurés autorisés disponibles et libres (C-02, C-05, C-03) ; puis les mêmes
 * questions face aux autres soutenances du brouillon. Comme C-01 à C-06 n'exigent rien d'autre d'un
 * jury que des membres distincts, ce test est exact : si aucun créneau ne passe les quatre premiers,
 * la soutenance est impossible avec les données de la génération (H-22, les soutenances des autres
 * filières sont tenues pour fixes). Sinon, elle n'est jamais dite impossible.
 */
@Component
public class DiagnosticNonPlacees {

    /** Taille de la colonne {@code motif}. */
    static final int LONGUEUR_MAX = 500;
    /** Jurés sans disponibilité nommés dans le constat ; les autres sont comptés. */
    static final int NOMS_CITES = 3;
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH);

    private final CompositionJury composition;

    public DiagnosticNonPlacees(CompositionJury composition) {
        this.composition = composition;
    }

    /** Le constat d'une soutenance non placée : sa cause principale, la répartition et le texte. */
    public record Constat(long projetId, CauseNonPlacement cause, Repartition repartition, String motif) {
    }

    /** Un constat par soutenance non placée, dans l'ordre du résultat. */
    public List<Constat> diagnostiquer(ProblemePlanning probleme, ResultatPlanning resultat) {
        if (resultat.nonPlaces().isEmpty()) {
            return List.of();
        }
        Map<Long, ProjetAPlacer> projets = probleme.projets().stream()
                .collect(Collectors.toMap(ProjetAPlacer::id, Function.identity()));
        Occupations occupations = new Occupations(probleme, resultat);
        return resultat.nonPlaces().stream().map(NonPlace::projetId)
                .map(id -> occupations.constat(projets.get(id))).toList();
    }

    /** Ce qui est pris à chaque créneau, calculé une fois pour toutes les soutenances non placées. */
    private final class Occupations {

        private final ProblemePlanning probleme;
        private final List<CreneauPlanning> creneaux;
        private final List<Set<Long>> personnesAilleurs = new ArrayList<>();
        private final List<Set<Long>> sallesAilleurs = new ArrayList<>();
        private final List<Set<Long>> personnesBrouillon = new ArrayList<>();
        private final List<Set<Long>> sallesBrouillon = new ArrayList<>();
        private final Map<Long, boolean[]> disponibles = new HashMap<>();

        Occupations(ProblemePlanning probleme, ResultatPlanning resultat) {
            this.probleme = probleme;
            this.creneaux = probleme.creneaux().stream()
                    .sorted(Comparator.comparing((CreneauPlanning c) -> c.plage().date())
                            .thenComparing(c -> c.plage().debut()).thenComparingLong(CreneauPlanning::id))
                    .toList();
            Map<Long, Plage> plages = probleme.creneaux().stream()
                    .collect(Collectors.toMap(CreneauPlanning::id, CreneauPlanning::plage));
            List<Occupation> brouillon = resultat.placements().stream()
                    .map(p -> new Occupation(plages.get(p.creneauId()), p.salleId(),
                            p.jury().values().stream().map(Personne::id).collect(Collectors.toSet())))
                    .toList();
            for (CreneauPlanning c : creneaux) {
                remplir(c.plage(), probleme.occupations(), personnesAilleurs, sallesAilleurs);
                remplir(c.plage(), brouillon, personnesBrouillon, sallesBrouillon);
            }
        }

        private static void remplir(Plage plage, List<Occupation> occupations, List<Set<Long>> personnes,
                List<Set<Long>> salles) {
            Set<Long> p = new HashSet<>();
            Set<Long> s = new HashSet<>();
            occupations.stream().filter(o -> o.plage().chevauche(plage)).forEach(o -> {
                p.addAll(o.personnes());
                s.add(o.salleId());
            });
            personnes.add(p);
            salles.add(s);
        }

        private boolean disponible(long personne, int i) {
            return disponibles.computeIfAbsent(personne, id -> {
                boolean[] d = new boolean[creneaux.size()];
                for (int k = 0; k < d.length; k++) {
                    d[k] = probleme.disponible(id, creneaux.get(k).plage());
                }
                return d;
            })[i];
        }

        Constat constat(ProjetAPlacer projet) {
            int places = (int) composition.places(projet).stream().filter(CompositionJury.Place::libre).count();
            Map<Blocage, Integer> nombres = new EnumMap<>(Blocage.class);
            int premierLibre = -1;
            int meilleurJury = -1;
            int creneauMeilleurJury = -1;
            for (int i = 0; i < creneaux.size(); i++) {
                Essai essai = essayer(projet, i, places);
                nombres.merge(essai.blocage(), 1, Integer::sum);
                if (essai.blocage() == Blocage.LIBRE && premierLibre < 0) {
                    premierLibre = i;
                }
                if (essai.blocage() == Blocage.JURES_INSUFFISANTS && essai.jures() > meilleurJury) {
                    meilleurJury = essai.jures();
                    creneauMeilleurJury = i;
                }
            }
            Repartition repartition = new Repartition(nombres);
            CauseNonPlacement cause = premierLibre >= 0 ? CauseNonPlacement.PLACE_ENCORE_LIBRE
                    : repartition.creneaux().keySet().stream().anyMatch(b -> !b.horsBrouillon())
                            ? CauseNonPlacement.CONCURRENCE
                            : CauseNonPlacement.de(repartition.principal());
            String constat = switch (cause) {
                case PLACE_ENCORE_LIBRE -> "Le créneau du " + quand(premierLibre) + " semble encore possible dans ce "
                        + "brouillon : encadrant, salle et jurés y sont libres. Le calcul s'est arrêté sans l'utiliser.";
                case CONCURRENCE -> concurrence(repartition);
                case ENCADRANT_INDISPONIBLE -> repartition.nombre(Blocage.ENCADRANT_INDISPONIBLE) == repartition.total()
                        ? projet.encadrant().nom() + ", l'encadrant, n'a déclaré aucune disponibilité couvrant un "
                                + "créneau de la période."
                        : projet.encadrant().nom() + ", l'encadrant, n'est pas disponible "
                                + portee(repartition, Blocage.ENCADRANT_INDISPONIBLE) + ".";
                case ENCADRANT_PRIS_AILLEURS -> projet.encadrant().nom() + ", l'encadrant, siège déjà dans une autre "
                        + "filière " + portee(repartition, Blocage.ENCADRANT_PRIS_AILLEURS) + ".";
                case SALLES_PRISES_AILLEURS -> "Toutes les salles actives sont prises par d'autres filières "
                        + portee(repartition, Blocage.SALLES_PRISES_AILLEURS) + ".";
                case JURES_INSUFFISANTS -> jures(projet, places, meilleurJury, creneauMeilleurJury);
            };
            String debut = cause.demontree()
                    ? "Aucun créneau de la période ne convient avec les données de la génération. "
                    : "";
            return new Constat(projet.id(), cause, repartition, motif(debut + constat, repartition.texte()));
        }

        /** Le premier blocage rencontré sur le créneau i ; pour les jurés, combien conviennent. */
        private Essai essayer(ProjetAPlacer projet, int i, int places) {
            long encadrant = projet.encadrant().id();
            boolean interne = projet.encadrantInterne();
            if (interne && !disponible(encadrant, i)) {
                return new Essai(Blocage.ENCADRANT_INDISPONIBLE, 0);
            }
            if (interne && personnesAilleurs.get(i).contains(encadrant)) {
                return new Essai(Blocage.ENCADRANT_PRIS_AILLEURS, 0);
            }
            List<Long> salles = probleme.salles().stream().map(SallePlanning::id)
                    .filter(s -> !sallesAilleurs.get(i).contains(s)).toList();
            if (salles.isEmpty()) {
                return new Essai(Blocage.SALLES_PRISES_AILLEURS, 0);
            }
            List<Long> jures = probleme.jures().stream().map(Personne::id)
                    .filter(j -> j != encadrant && disponible(j, i) && !personnesAilleurs.get(i).contains(j))
                    .toList();
            if (jures.size() < places) {
                return new Essai(Blocage.JURES_INSUFFISANTS, jures.size());
            }
            if (interne && personnesBrouillon.get(i).contains(encadrant)) {
                return new Essai(Blocage.ENCADRANT_PRIS_BROUILLON, 0);
            }
            if (sallesBrouillon.get(i).containsAll(salles)) {
                return new Essai(Blocage.SALLES_PRISES_BROUILLON, 0);
            }
            long libres = jures.stream().filter(j -> !personnesBrouillon.get(i).contains(j)).count();
            return new Essai(libres < places ? Blocage.JURES_PRIS_BROUILLON : Blocage.LIBRE, 0);
        }

        private String concurrence(Repartition repartition) {
            int possibles = repartition.creneaux().entrySet().stream().filter(e -> !e.getKey().horsBrouillon())
                    .mapToInt(Map.Entry::getValue).sum();
            return "Possible si on la considère seule, sur " + possibles + " créneau" + (possibles > 1 ? "x" : "")
                    + ", mais " + (possibles > 1 ? "ils sont occupés" : "il est occupé")
                    + " par d'autres soutenances de ce brouillon. Ce constat ne dit pas si un autre planning "
                    + "pourrait la placer.";
        }

        private String jures(ProjetAPlacer projet, int places, int meilleur, int creneau) {
            StringBuilder texte = new StringBuilder("Il faut ").append(places)
                    .append(" jurés autorisés disponibles et libres")
                    .append(projet.encadrantInterne() ? " en plus de l'encadrant" : " (encadrant externe)")
                    .append(meilleur == 0 ? " ; aucun ne l'est sur les créneaux possibles."
                            : " ; au mieux " + meilleur + (meilleur > 1 ? " le sont" : " l'est")
                                    + " sur un même créneau (" + quand(creneau) + ").");
            List<Personne> autres = probleme.jures().stream().filter(j -> j.id() != projet.encadrant().id()).toList();
            List<String> sansDispo = autres.stream().filter(j -> aucuneDisponibilite(j.id()))
                    .map(Personne::nom).sorted().toList();
            if (!sansDispo.isEmpty()) {
                texte.append(" Jurés autorisés sans aucune disponibilité déclarée sur la période : ")
                        .append(sansDispo.size()).append(" sur ").append(autres.size()).append(" (")
                        .append(noms(sansDispo)).append(").");
            }
            return texte.toString();
        }

        private boolean aucuneDisponibilite(long personne) {
            for (int i = 0; i < creneaux.size(); i++) {
                if (disponible(personne, i)) {
                    return false;
                }
            }
            return true;
        }

        private String quand(int i) {
            Plage plage = creneaux.get(i).plage();
            return JOUR.format(plage.date()) + " à " + plage.debut().getHour() + " h "
                    + String.format("%02d", plage.debut().getMinute());
        }
    }

    /** Le blocage d'un créneau et, pour {@link Blocage#JURES_INSUFFISANTS}, le nombre de jurés qui conviennent. */
    private record Essai(Blocage blocage, int jures) {
    }

    /** « A, B, C et 2 autres » : au plus {@link #NOMS_CITES} noms. */
    static String noms(List<String> noms) {
        if (noms.size() <= NOMS_CITES) {
            return noms.size() == 1 ? noms.get(0)
                    : String.join(", ", noms.subList(0, noms.size() - 1)) + " et " + noms.get(noms.size() - 1);
        }
        int reste = noms.size() - NOMS_CITES;
        return String.join(", ", noms.subList(0, NOMS_CITES)) + " et " + reste + " autre" + (reste > 1 ? "s" : "");
    }

    /**
     * « sur 8 des 20 créneaux » ; « sur les 20 créneaux de la période » ou « sur le seul créneau de la
     * période » quand le blocage les touche tous.
     */
    static String portee(Repartition repartition, Blocage blocage) {
        int nombre = repartition.nombre(blocage);
        int total = repartition.total();
        if (nombre < total) {
            return "sur " + nombre + " des " + total + " créneaux";
        }
        return total == 1 ? "sur le seul créneau de la période" : "sur les " + total + " créneaux de la période";
    }

    /**
     * Le constat suivi de la répartition, en {@link #LONGUEUR_MAX} caractères au plus : si c'est trop
     * long, seul le constat est coupé, jamais la répartition.
     */
    static String motif(String constat, String repartition) {
        int place = LONGUEUR_MAX - repartition.length() - 1;
        if (place < 2) {
            // Impossible avec les huit blocages et des nombres réalistes ; garde-fou pour la colonne.
            return tronquer(repartition, LONGUEUR_MAX);
        }
        return tronquer(constat, place) + " " + repartition;
    }

    static String tronquer(String texte, int longueur) {
        return texte.length() <= longueur ? texte : texte.substring(0, longueur - 1) + "…";
    }
}
