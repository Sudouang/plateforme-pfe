package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import td.insta.pfe.soutenance.DiagnosticNonPlacees.Constat;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * US-43 : le constat d'une soutenance non placée, établi sur le planning final. Un cas par cause, la
 * répartition des créneaux (sa somme est toujours le nombre de créneaux), et une vérification croisée
 * sur les jeux de l'US-42, avec le glouton et avec Timefold.
 */
class DiagnosticNonPlaceesTest {

    private static final Logger JOURNAL = LoggerFactory.getLogger(DiagnosticNonPlaceesTest.class);

    private static final LocalDate LUNDI = LocalDate.of(2026, 6, 15);

    private static final Personne ALI = new Personne(1, "Ali");
    private static final Personne FATIME = new Personne(2, "Fatimé");
    private static final Personne HASSAN = new Personne(3, "Hassan");
    private static final Personne MARIAM = new Personne(4, "Mariam");
    private static final Personne EXTERNE = new Personne(99, "Externe");

    private static final CreneauPlanning C800 = creneau(10, "08:00", "08:45");
    private static final CreneauPlanning C845 = creneau(11, "08:45", "09:30");
    private static final CreneauPlanning C930 = creneau(12, "09:30", "10:15");
    private static final SallePlanning SALLE_A = new SallePlanning(100, "Salle A");
    private static final SallePlanning SALLE_B = new SallePlanning(101, "Salle B");
    private static final Occupation AUTRE_FILIERE_SALLE_A = new Occupation(plage("08:00", "09:30"), SALLE_A.id(),
            Set.of());

    /**
     * Soutenances non placées contrôlées par la vérification croisée, par jeu : glouton, puis Timefold.
     * Les jeux 20, 50 et 100 sont placés en entier : ils n'apportent aucun contrôle du constat, seulement
     * celui qu'il n'en produit pas. Seul le jeu difficile en contrôle.
     */
    private static final Map<String, List<Integer>> CONTROLEES = Map.of("20", List.of(0, 0), "50", List.of(0, 0),
            "100", List.of(0, 0), "difficile", List.of(30, 30));

    private static final String DEMONTRE = "Aucun créneau de la période ne convient avec les données de la génération. ";

    private final CompositionJury composition = new CompositionJury();
    private final AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
    private final VerificateurContraintes verificateur = new VerificateurContraintes(composition);
    private final DiagnosticNonPlacees diagnostic = new DiagnosticNonPlacees(composition);

    private static CreneauPlanning creneau(long id, String debut, String fin) {
        return new CreneauPlanning(id, plage(debut, fin));
    }

    private static Plage plage(String debut, String fin) {
        return new Plage(LUNDI, LocalTime.parse(debut), LocalTime.parse(fin));
    }

    private static ProjetAPlacer projet(long id, Personne encadrant) {
        return new ProjetAPlacer(id, encadrant, encadrant != EXTERNE);
    }

    /** Toute la matinée de 8 h à 10 h 15 : les trois créneaux. */
    private static List<Plage> matin() {
        return List.of(plage("08:00", "10:15"));
    }

    /** Glouton, puis diagnostic du seul projet non placé. */
    private Constat seulConstat(ProblemePlanning probleme) {
        List<Constat> constats = diagnostic.diagnostiquer(probleme, glouton.resoudre(probleme));
        assertThat(constats).hasSize(1);
        return constats.get(0);
    }

    @Test
    void unEncadrantSansAucuneDisponibiliteEstUneCauseDemontree() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM),
                Map.of(HASSAN.id(), matin(), MARIAM.id(), matin()), List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.ENCADRANT_INDISPONIBLE);
        assertThat(c.cause().demontree()).isTrue();
        assertThat(c.repartition().principal()).isEqualTo(Blocage.ENCADRANT_INDISPONIBLE);
        assertThat(c.motif()).isEqualTo(DEMONTRE + "Ali, l'encadrant, n'a déclaré aucune disponibilité couvrant "
                + "un créneau de la période. Sur 2 créneaux : encadrant indisponible sur 2.");
    }

    @Test
    void unEncadrantPrisDansUneAutreFiliereEstUneCauseDemontree() {
        Occupation aliAilleurs = new Occupation(plage("08:00", "09:30"), 555, Set.of(ALI.id()));
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()), List.of(aliAilleurs));

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.ENCADRANT_PRIS_AILLEURS);
        assertThat(c.motif()).isEqualTo(DEMONTRE + "Ali, l'encadrant, siège déjà dans une autre filière sur les 2 "
                + "créneaux de la période. Sur 2 créneaux : encadrant pris dans une autre filière sur 2.");
    }

    @Test
    void desSallesToutesPrisesParDAutresFilieresSontUneCauseDemontree() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()),
                List.of(AUTRE_FILIERE_SALLE_A));

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.SALLES_PRISES_AILLEURS);
        assertThat(c.motif()).isEqualTo(DEMONTRE + "Toutes les salles actives sont prises par d'autres filières sur "
                + "les 2 créneaux de la période. Sur 2 créneaux : salles prises par d'autres filières sur 2.");
    }

    @Test
    void desJuresInsuffisantsDonnentLeMeilleurCreneauEtLesJuresSansDisponibilite() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, FATIME, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), HASSAN.id(), List.of(plage("08:00", "08:45"))), List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.JURES_INSUFFISANTS);
        assertThat(c.motif()).isEqualTo(DEMONTRE + "Il faut 2 jurés autorisés disponibles et libres en plus de "
                + "l'encadrant ; au mieux 1 l'est sur un même créneau (lundi 15 juin à 8 h 00). Jurés autorisés "
                + "sans aucune disponibilité déclarée sur la période : 2 sur 3 (Fatimé et Mariam). Sur 2 créneaux : "
                + "jurés autorisés disponibles insuffisants sur 2.");
    }

    @Test
    void unEncadrantExterneDemandeTroisJuresDeLINSTA() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, EXTERNE)), List.of(C800),
                List.of(SALLE_A), List.of(ALI, HASSAN), Map.of(ALI.id(), matin(), HASSAN.id(), matin()), List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.JURES_INSUFFISANTS);
        assertThat(c.motif()).contains("Il faut 3 jurés autorisés disponibles et libres (encadrant externe) ; au "
                + "mieux 2 le sont sur un même créneau (lundi 15 juin à 8 h 00).").doesNotContain("sans aucune disponibilité");
    }

    @Test
    void aucunJureNeConvientSurLesCreneauxPossibles() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800),
                List.of(SALLE_A), List.of(ALI, HASSAN), Map.of(ALI.id(), matin()), List.of());

        assertThat(seulConstat(probleme).motif()).contains("en plus de l'encadrant ; aucun ne l'est sur les "
                + "créneaux possibles. Jurés autorisés sans aucune disponibilité déclarée sur la période : 1 sur 1 "
                + "(Hassan).");
    }

    /** B : plusieurs blocages ; la cause est le plus fréquent, la répartition les donne tous. */
    @Test
    void plusieursBlocagesLaCausePrincipaleEstLePlusFrequent() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845, C930),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM),
                Map.of(ALI.id(), List.of(plage("08:00", "08:45")), HASSAN.id(), matin()), List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.ENCADRANT_INDISPONIBLE);
        assertThat(c.repartition().nombre(Blocage.ENCADRANT_INDISPONIBLE)).isEqualTo(2);
        assertThat(c.repartition().nombre(Blocage.JURES_INSUFFISANTS)).isEqualTo(1);
        assertThat(c.repartition().total()).isEqualTo(3);
        assertThat(c.motif()).isEqualTo(DEMONTRE + "Ali, l'encadrant, n'est pas disponible sur 2 des 3 créneaux. "
                + "Sur 3 créneaux : encadrant indisponible sur 2, jurés autorisés disponibles insuffisants sur 1.");
    }

    /** D : deux projets du même encadrant pour un seul créneau. */
    @Test
    void uneSoutenancePossibleSeuleMaisPriseParLeBrouillonNEstPasDiteImpossible() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI), projet(2, ALI)), List.of(C800),
                List.of(SALLE_A, SALLE_B), List.of(ALI, FATIME, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), FATIME.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()),
                List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.CONCURRENCE);
        assertThat(c.cause().demontree()).isFalse();
        assertThat(c.repartition().principal()).isEqualTo(Blocage.ENCADRANT_PRIS_BROUILLON);
        assertThat(c.motif()).isEqualTo("Possible si on la considère seule, sur 1 créneau, mais il est occupé par "
                + "d'autres soutenances de ce brouillon. Ce constat ne dit pas si un autre planning pourrait la "
                + "placer. Sur 1 créneau : encadrant pris par une autre soutenance du brouillon sur 1.")
                .doesNotContainIgnoringCase("impossible");
    }

    @Test
    void lesSallesPrisesParLeBrouillonSontUneConcurrence() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI), projet(2, FATIME)),
                List.of(C800), List.of(SALLE_A), List.of(ALI, FATIME, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), FATIME.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()),
                List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.CONCURRENCE);
        assertThat(c.repartition().creneaux()).containsOnlyKeys(Blocage.SALLES_PRISES_BROUILLON);
    }

    @Test
    void lesJuresPrisParLeBrouillonSontUneConcurrence() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI), projet(2, FATIME)),
                List.of(C800), List.of(SALLE_A, SALLE_B), List.of(ALI, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), FATIME.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()),
                List.of());
        ResultatPlanning resultat = new ResultatPlanning(List.of(new Placement(1, C800.id(), SALLE_A.id(),
                Map.of(RoleJury.ENCADRANT, ALI, RoleJury.PRESIDENT, HASSAN, RoleJury.RAPPORTEUR, MARIAM))),
                List.of(new NonPlace(2)), 0);

        Constat c = diagnostic.diagnostiquer(probleme, resultat).get(0);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.CONCURRENCE);
        assertThat(c.repartition().creneaux()).containsOnlyKeys(Blocage.JURES_PRIS_BROUILLON);
    }

    /** B : concurrence sur un créneau, encadrant indisponible sur les autres : c'est lui qui guide le conseil. */
    @Test
    void uneConcurrenceGardeLeBlocageLePlusFrequentPourLeConseil() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI), projet(2, ALI)),
                List.of(C800, C845, C930), List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM),
                Map.of(ALI.id(), List.of(plage("08:00", "08:45")), HASSAN.id(), matin(), MARIAM.id(), matin()),
                List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.CONCURRENCE);
        assertThat(c.repartition().principal()).isEqualTo(Blocage.ENCADRANT_INDISPONIBLE);
        assertThat(c.motif()).endsWith("Sur 3 créneaux : encadrant indisponible sur 2, encadrant pris par une autre "
                + "soutenance du brouillon sur 1.");
    }

    /**
     * A : le calcul s'est arrêté (temps limite de Timefold) alors qu'un créneau reste libre. Le constat
     * le dit, et la soutenance n'est pas placée pour autant : le résultat reste celui de l'algorithme.
     */
    @Test
    void unCreneauEncoreLibreEstSignaleSansPlacerLaSoutenance() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM),
                Map.of(ALI.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()), List.of());
        ResultatPlanning arrete = new ResultatPlanning(List.of(), List.of(new NonPlace(1)), 0);

        Constat c = diagnostic.diagnostiquer(probleme, arrete).get(0);

        assertThat(c.cause()).isEqualTo(CauseNonPlacement.PLACE_ENCORE_LIBRE);
        assertThat(c.cause().demontree()).isFalse();
        assertThat(c.repartition().principal()).isNull();
        assertThat(c.motif()).isEqualTo("Le créneau du lundi 15 juin à 8 h 00 semble encore possible dans ce "
                + "brouillon : encadrant, salle et jurés y sont libres. Le calcul s'est arrêté sans l'utiliser. "
                + "Sur 2 créneaux : encadrant, salle et jurés libres sur 2.");
        assertThat(arrete.placements()).isEmpty();
        // Le créneau annoncé est réellement possible : la soutenance y tiendrait sans violation.
        ResultatPlanning complete = new ResultatPlanning(List.of(new Placement(1, C800.id(), SALLE_A.id(),
                Map.of(RoleJury.ENCADRANT, ALI, RoleJury.PRESIDENT, HASSAN, RoleJury.RAPPORTEUR, MARIAM))),
                List.of(), 0);
        assertThat(verificateur.violations(probleme, complete)).isEmpty();
    }

    @Test
    void sansSoutenanceNonPlaceeAucunConstat() {
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800), List.of(SALLE_A),
                List.of(ALI, HASSAN, MARIAM), Map.of(ALI.id(), matin(), HASSAN.id(), matin(), MARIAM.id(), matin()),
                List.of());

        assertThat(diagnostic.diagnostiquer(probleme, glouton.resoudre(probleme))).isEmpty();
    }

    @Test
    void auDelaDeTroisJuresSansDisponibiliteLesAutresSontComptes() {
        assertThat(DiagnosticNonPlacees.noms(List.of("A"))).isEqualTo("A");
        assertThat(DiagnosticNonPlacees.noms(List.of("A", "B", "C"))).isEqualTo("A, B et C");
        assertThat(DiagnosticNonPlacees.noms(List.of("A", "B", "C", "D"))).isEqualTo("A, B, C et 1 autre");
        assertThat(DiagnosticNonPlacees.noms(List.of("A", "B", "C", "D", "E"))).isEqualTo("A, B, C et 2 autres");
    }

    /**
     * Trois blocages, aucun majoritaire (8, 7 et 5 sur 20) : le constat donne le nombre exact, pas « la
     * plupart ».
     */
    @Test
    void sansBlocageMajoritaireLeConstatDonneLeNombreExact() {
        List<CreneauPlanning> vingt = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            LocalTime debut = LocalTime.of(8, 0).plusMinutes(30L * i);
            vingt.add(new CreneauPlanning(200 + i, new Plage(LUNDI, debut, debut.plusMinutes(30))));
        }
        Plage aliDispo = new Plage(LUNDI, LocalTime.of(12, 0), LocalTime.of(18, 0));
        Occupation aliAilleurs = new Occupation(new Plage(LUNDI, LocalTime.of(12, 0), LocalTime.of(15, 30)), 555,
                Set.of(ALI.id()));
        Occupation salleAilleurs = new Occupation(new Plage(LUNDI, LocalTime.of(15, 30), LocalTime.of(18, 0)),
                SALLE_A.id(), Set.of());
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), vingt, List.of(SALLE_A),
                List.of(ALI, HASSAN, MARIAM), Map.of(ALI.id(), List.of(aliDispo), HASSAN.id(), List.of(aliDispo),
                        MARIAM.id(), List.of(aliDispo)), List.of(aliAilleurs, salleAilleurs));

        Constat c = seulConstat(probleme);

        assertThat(c.repartition().creneaux()).containsExactlyInAnyOrderEntriesOf(Map.of(
                Blocage.ENCADRANT_INDISPONIBLE, 8, Blocage.ENCADRANT_PRIS_AILLEURS, 7,
                Blocage.SALLES_PRISES_AILLEURS, 5));
        assertThat(c.cause()).isEqualTo(CauseNonPlacement.ENCADRANT_INDISPONIBLE);
        assertThat(c.motif()).isEqualTo(DEMONTRE + "Ali, l'encadrant, n'est pas disponible sur 8 des 20 créneaux. "
                + "Sur 20 créneaux : encadrant indisponible sur 8, encadrant pris dans une autre filière sur 7, "
                + "salles prises par d'autres filières sur 5.").doesNotContain("plupart");
    }

    @Test
    void laPorteeDitLeNombreExactOuTousLesCreneaux() {
        Repartition r = new Repartition(Map.of(Blocage.ENCADRANT_PRIS_AILLEURS, 7, Blocage.JURES_INSUFFISANTS, 13));
        assertThat(DiagnosticNonPlacees.portee(r, Blocage.ENCADRANT_PRIS_AILLEURS)).isEqualTo("sur 7 des 20 créneaux");
        Repartition seul = new Repartition(Map.of(Blocage.SALLES_PRISES_AILLEURS, 1));
        assertThat(DiagnosticNonPlacees.portee(seul, Blocage.SALLES_PRISES_AILLEURS))
                .isEqualTo("sur le seul créneau de la période");
        Repartition un = new Repartition(Map.of(Blocage.ENCADRANT_INDISPONIBLE, 1, Blocage.JURES_INSUFFISANTS, 4));
        assertThat(DiagnosticNonPlacees.portee(un, Blocage.ENCADRANT_INDISPONIBLE)).isEqualTo("sur 1 des 5 créneaux");
    }

    /** Un constat trop long est coupé, jamais la répartition, même la plus longue possible. */
    @Test
    void unMotifTropLongGardeLaRepartitionEntiere() {
        Map<Blocage, Integer> tous = new java.util.EnumMap<>(Blocage.class);
        for (Blocage b : Blocage.values()) {
            tous.put(b, 1000 + b.ordinal());
        }
        String repartition = new Repartition(tous).texte();
        String motif = DiagnosticNonPlacees.motif("x".repeat(600), repartition);

        assertThat(motif).hasSize(DiagnosticNonPlacees.LONGUEUR_MAX).endsWith(" " + repartition).contains("… ");
        assertThat(DiagnosticNonPlacees.motif("court.", "Sur 1 créneau : place libre sur 1."))
                .isEqualTo("court. Sur 1 créneau : place libre sur 1.");
        assertThat(DiagnosticNonPlacees.motif("court.", "y".repeat(600))).hasSize(DiagnosticNonPlacees.LONGUEUR_MAX);
    }

    /** Des noms de jurés très longs : le motif tient dans la colonne et finit par la répartition. */
    @Test
    void desNomsTresLongsNeCoupentPasLaRepartition() {
        List<Personne> jures = new ArrayList<>(List.of(ALI));
        Map<Long, List<Plage>> dispos = new HashMap<>(Map.of(ALI.id(), matin()));
        for (int i = 0; i < 6; i++) {
            jures.add(new Personne(50 + i, "Juré au nom vraiment très très long numéro " + i + " ".repeat(40) + "fin"));
        }
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), jures, dispos, List.of());

        Constat c = seulConstat(probleme);

        assertThat(c.motif()).hasSizeLessThanOrEqualTo(DiagnosticNonPlacees.LONGUEUR_MAX)
                .endsWith(c.repartition().texte());
    }

    @Test
    void laRepartitionSeRelitTelleQuelleEnregistree() {
        Repartition r = new Repartition(Map.of(Blocage.ENCADRANT_INDISPONIBLE, 19, Blocage.JURES_INSUFFISANTS, 1,
                Blocage.LIBRE, 0));
        RepartitionConvertisseur convertisseur = new RepartitionConvertisseur();

        String colonne = convertisseur.convertToDatabaseColumn(r);

        assertThat(colonne).isEqualTo("ENCADRANT_INDISPONIBLE:19,JURES_INSUFFISANTS:1");
        assertThat(convertisseur.convertToEntityAttribute(colonne)).isEqualTo(r);
        assertThat(convertisseur.convertToEntityAttribute("").total()).isZero();
        assertThat(convertisseur.convertToDatabaseColumn(null)).isNull();
        assertThat(convertisseur.convertToEntityAttribute(null)).isNull();
    }

    /**
     * Vérification croisée sur les jeux de l'US-42, avec les deux algorithmes : pour chaque soutenance
     * non placée, la répartition compte tous les créneaux ; une cause démontrée est confirmée par un
     * calcul indépendant (aucun créneau possible même seule) ; une concurrence a au moins un créneau
     * possible seule, et aucun n'est libre dans le planning final ; tout créneau dit libre l'est.
     */
    @ParameterizedTest
    @ValueSource(strings = { "20", "50", "100", "difficile" })
    void leConstatEstCoherentAvecLePlanningFinal(String jeu) {
        ProblemePlanning probleme = JeuxPlanning.jeu(jeu);
        SolveurTimefold timefold = new SolveurTimefold(glouton, verificateur, 1, 2, 4, 1, 25, 10, 42);
        List<ResultatPlanning> resultats = List.of(glouton.resoudre(probleme),
                timefold.resoudre(probleme, new TerminationConfig().withMoveCountLimit(5_000L)));

        List<Integer> verifiees = new ArrayList<>();
        for (ResultatPlanning resultat : resultats) {
            int controlees = 0;
            Map<Long, ProjetAPlacer> projets = probleme.projets().stream()
                    .collect(Collectors.toMap(ProjetAPlacer::id, Function.identity()));
            for (Constat c : diagnostic.diagnostiquer(probleme, resultat)) {
                ProjetAPlacer projet = projets.get(c.projetId());
                int possiblesSeule = possibles(probleme, projet, List.of());
                int libres = possibles(probleme, projet, resultat.placements());
                assertThat(c.repartition().total()).isEqualTo(probleme.creneaux().size());
                assertThat(c.repartition().nombre(Blocage.LIBRE)).isEqualTo(libres);
                int horsBrouillon = c.repartition().creneaux().entrySet().stream()
                        .filter(e -> e.getKey().horsBrouillon()).mapToInt(Map.Entry::getValue).sum();
                assertThat(probleme.creneaux().size() - horsBrouillon).isEqualTo(possiblesSeule);
                switch (c.cause()) {
                    case PLACE_ENCORE_LIBRE -> assertThat(libres).isPositive();
                    case CONCURRENCE -> assertThat(possiblesSeule).isPositive();
                    default -> assertThat(possiblesSeule).isZero();
                }
                if (c.cause() != CauseNonPlacement.PLACE_ENCORE_LIBRE) {
                    assertThat(libres).isZero();
                }
                assertThat(c.motif()).hasSizeLessThanOrEqualTo(DiagnosticNonPlacees.LONGUEUR_MAX);
                controlees++;
            }
            verifiees.add(controlees);
        }
        JOURNAL.info("Vérification croisée US-43, jeu {} : {} non placée(s) contrôlée(s) avec le glouton, {} avec "
                + "Timefold.", jeu, verifiees.get(0), verifiees.get(1));
        assertThat(verifiees).isEqualTo(CONTROLEES.get(jeu));
    }

    /**
     * Calcul indépendant, sans {@link DiagnosticNonPlacees} : le nombre de créneaux où la soutenance
     * tiendrait, compte tenu des autres filières et des soutenances déjà placées données.
     */
    private int possibles(ProblemePlanning probleme, ProjetAPlacer projet, List<Placement> placees) {
        Map<Long, Plage> plages = new HashMap<>();
        probleme.creneaux().forEach(c -> plages.put(c.id(), c.plage()));
        List<Occupation> prises = new ArrayList<>(probleme.occupations());
        placees.forEach(p -> prises.add(new Occupation(plages.get(p.creneauId()), p.salleId(),
                p.jury().values().stream().map(Personne::id).collect(Collectors.toSet()))));
        int places = projet.encadrantInterne() ? 2 : 3;
        int total = 0;
        for (CreneauPlanning c : probleme.creneaux()) {
            Set<Long> personnes = new HashSet<>();
            Set<Long> salles = new HashSet<>();
            for (Occupation o : prises) {
                if (o.plage().chevauche(c.plage())) {
                    personnes.addAll(o.personnes());
                    salles.add(o.salleId());
                }
            }
            long encadrant = projet.encadrant().id();
            boolean encadrantOk = !projet.encadrantInterne()
                    || (probleme.disponible(encadrant, c.plage()) && !personnes.contains(encadrant));
            boolean salleOk = probleme.salles().stream().anyMatch(s -> !salles.contains(s.id()));
            long jures = probleme.jures().stream().filter(j -> j.id() != encadrant
                    && probleme.disponible(j.id(), c.plage()) && !personnes.contains(j.id())).count();
            if (encadrantOk && salleOk && jures >= places) {
                total++;
            }
        }
        return total;
    }

    /** Durée du diagnostic sur les plus gros jeux : il ne doit pas peser sur les 30 s de la génération. */
    @ParameterizedTest
    @ValueSource(strings = { "100", "difficile" })
    void leDiagnosticEstRapide(String jeu) {
        ProblemePlanning probleme = JeuxPlanning.jeu(jeu);
        ResultatPlanning resultat = glouton.resoudre(probleme);
        // Pire cas : toutes les soutenances à diagnostiquer, même celles que le glouton a placées.
        ResultatPlanning toutes = new ResultatPlanning(List.of(),
                probleme.projets().stream().map(p -> new NonPlace(p.id())).toList(), 0);

        long debut = System.nanoTime();
        diagnostic.diagnostiquer(probleme, resultat);
        diagnostic.diagnostiquer(probleme, toutes);
        long ms = (System.nanoTime() - debut) / 1_000_000;

        JOURNAL.info("Diagnostic US-43, jeu {} : {} ms.", jeu, ms);
        assertThat(ms).isLessThan(1_000);
    }
}
