package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/** US-41 : algorithme glouton et contraintes dures C-01 à C-06, sans base de données. */
class AlgorithmeGloutonTest {

    private static final LocalDate LUNDI = LocalDate.of(2026, 6, 15);

    private static final Personne ALI = new Personne(1, "Ali");
    private static final Personne FATIME = new Personne(2, "Fatimé");
    private static final Personne HASSAN = new Personne(3, "Hassan");
    private static final Personne MARIAM = new Personne(4, "Mariam");
    private static final Personne EXTERNE = new Personne(99, "Externe");

    private static final CreneauPlanning C800 = creneau(10, LUNDI, "08:00", "08:45");
    private static final CreneauPlanning C845 = creneau(11, LUNDI, "08:45", "09:30");
    private static final SallePlanning SALLE_A = new SallePlanning(100, "Salle A");
    private static final SallePlanning SALLE_B = new SallePlanning(101, "Salle B");

    private final CompositionJury composition = new CompositionJury();
    private final AlgorithmeGlouton glouton = new AlgorithmeGlouton(composition);
    private final VerificateurContraintes verificateur = new VerificateurContraintes(composition);

    private static CreneauPlanning creneau(long id, LocalDate jour, String debut, String fin) {
        return new CreneauPlanning(id, new Plage(jour, LocalTime.parse(debut), LocalTime.parse(fin)));
    }

    private static Plage plage(String debut, String fin) {
        return new Plage(LUNDI, LocalTime.parse(debut), LocalTime.parse(fin));
    }

    private static ProjetAPlacer projet(long id, Personne encadrant) {
        return new ProjetAPlacer(id, encadrant, encadrant != EXTERNE);
    }

    private ResultatPlanning resoudre(ProblemePlanning probleme) {
        ResultatPlanning resultat = glouton.resoudre(probleme);
        assertThat(verificateur.violations(probleme, resultat)).isEmpty();
        return resultat;
    }

    private static Placement placement(ResultatPlanning r, long projet) {
        return r.placements().stream().filter(p -> p.projetId() == projet).findFirst().orElseThrow();
    }

    /**
     * L'exemple du plan : P3 (Fatimé, disponible à 8 h seulement) passe en premier ; P1 prend 8 h 45 ;
     * P2 ne trouve plus de jury. Pour P3, Ali (2 projets à placer) passe après Hassan et Mariam,
     * même s'il vient avant eux dans l'alphabet.
     */
    @Test
    void exempleDuPlanLaPlusContrainteDAbordEtLaChargeAvantLAlphabet() {
        Map<Long, List<Plage>> dispos = Map.of(
                ALI.id(), List.of(plage("08:00", "09:30")),
                FATIME.id(), List.of(plage("08:00", "08:45")),
                HASSAN.id(), List.of(plage("08:00", "09:30")),
                MARIAM.id(), List.of(plage("08:00", "09:30")));
        ProblemePlanning probleme = new ProblemePlanning(
                List.of(projet(1, ALI), projet(2, ALI), projet(3, FATIME)), List.of(C800, C845),
                List.of(SALLE_A, SALLE_B), List.of(ALI, FATIME, HASSAN, MARIAM), dispos, List.of());

        ResultatPlanning r = resoudre(probleme);

        Placement p3 = placement(r, 3);
        assertThat(p3.creneauId()).isEqualTo(C800.id());
        assertThat(p3.salleId()).isEqualTo(SALLE_A.id());
        assertThat(p3.jury()).containsEntry(RoleJury.ENCADRANT, FATIME).containsEntry(RoleJury.PRESIDENT, HASSAN)
                .containsEntry(RoleJury.RAPPORTEUR, MARIAM);
        Placement p1 = placement(r, 1);
        assertThat(p1.creneauId()).isEqualTo(C845.id());
        assertThat(p1.jury()).containsEntry(RoleJury.ENCADRANT, ALI).containsEntry(RoleJury.PRESIDENT, HASSAN)
                .containsEntry(RoleJury.RAPPORTEUR, MARIAM);
        assertThat(r.nonPlaces()).containsExactly(new NonPlace(2,
                "Pas assez de jurés autorisés disponibles et libres pour compléter le jury."));
    }

    @Test
    void unEncadrantExterneEstRemplaceParUnExaminateurDeLINSTA() {
        Map<Long, List<Plage>> dispos = Map.of(
                ALI.id(), List.of(plage("08:00", "09:30")),
                HASSAN.id(), List.of(plage("08:00", "09:30")),
                MARIAM.id(), List.of(plage("08:00", "09:30")));
        // L'encadrant externe n'a rien saisi : son absence ne bloque rien.
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, EXTERNE)), List.of(C800),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM), dispos, List.of());

        Placement p = placement(resoudre(probleme), 1);

        assertThat(p.jury()).doesNotContainKey(RoleJury.ENCADRANT)
                .containsOnlyKeys(RoleJury.PRESIDENT, RoleJury.RAPPORTEUR, RoleJury.EXAMINATEUR)
                .doesNotContainValue(EXTERNE);
    }

    @Test
    void unEncadrantSansDisponibiliteBloqueSaSoutenanceAvecUnMotifClair() {
        Map<Long, List<Plage>> dispos = Map.of(
                HASSAN.id(), List.of(plage("08:00", "09:30")),
                MARIAM.id(), List.of(plage("08:00", "09:30")));
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM), dispos, List.of());

        ResultatPlanning r = resoudre(probleme);

        assertThat(r.placements()).isEmpty();
        assertThat(r.nonPlaces()).containsExactly(new NonPlace(1,
                "L'encadrant Ali n'a indiqué aucune disponibilité sur les créneaux de la période."));
    }

    @Test
    void unEnseignantPrisDansUneAutreFiliereALaMemeHeureEstEvite() {
        Map<Long, List<Plage>> dispos = Map.of(
                ALI.id(), List.of(plage("08:00", "09:30")),
                HASSAN.id(), List.of(plage("08:00", "09:30")),
                MARIAM.id(), List.of(plage("08:00", "09:30")),
                FATIME.id(), List.of(plage("08:00", "09:30")));
        // Une autre filière, en créneaux de 60 min, occupe Hassan de 8 h à 9 h : il chevauche 8 h 45.
        Occupation autreFiliere = new Occupation(plage("08:00", "09:00"), 555, Set.of(HASSAN.id()));
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, FATIME, HASSAN, MARIAM), dispos, List.of(autreFiliere));

        Placement p = placement(resoudre(probleme), 1);

        assertThat(p.jury().values()).doesNotContain(HASSAN).contains(FATIME, MARIAM);
    }

    @Test
    void uneSalleOccupeeParUneAutreFiliereALaMemeHeureEstEvitee() {
        Map<Long, List<Plage>> dispos = Map.of(
                ALI.id(), List.of(plage("08:00", "08:45")),
                HASSAN.id(), List.of(plage("08:00", "08:45")),
                MARIAM.id(), List.of(plage("08:00", "08:45")));
        Occupation autreFiliere = new Occupation(plage("08:00", "09:00"), SALLE_A.id(), Set.of(FATIME.id()));
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800),
                List.of(SALLE_A, SALLE_B), List.of(ALI, HASSAN, MARIAM), dispos, List.of(autreFiliere));

        assertThat(placement(resoudre(probleme), 1).salleId()).isEqualTo(SALLE_B.id());

        ProblemePlanning sansAutreSalle = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM), dispos, List.of(autreFiliere));
        assertThat(resoudre(sansAutreSalle).nonPlaces()).extracting(NonPlace::motif)
                .containsExactly("Aucune salle n'est libre sur les créneaux possibles.");
    }

    @Test
    void unEncadrantDejaPrisAilleursSurSonSeulCreneauEstSignale() {
        Map<Long, List<Plage>> dispos = Map.of(
                ALI.id(), List.of(plage("08:00", "08:45")),
                HASSAN.id(), List.of(plage("08:00", "09:30")),
                MARIAM.id(), List.of(plage("08:00", "09:30")));
        Occupation autreFiliere = new Occupation(plage("08:00", "08:45"), 555, Set.of(ALI.id()));
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI)), List.of(C800, C845),
                List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM), dispos, List.of(autreFiliere));

        assertThat(resoudre(probleme).nonPlaces()).extracting(NonPlace::motif)
                .containsExactly("L'encadrant Ali est déjà pris sur tous les créneaux où il est disponible.");
    }

    /** Jeux de 20, 50 et 100 soutenances (cahier des charges, 6.4) : aucune contrainte dure violée. */
    @ParameterizedTest
    @ValueSource(ints = { 20, 50, 100 })
    void lesJeuxDeTestRespectentLesContraintesDures(int soutenances) {
        ProblemePlanning probleme = jeuDeTest(soutenances, 42);

        ResultatPlanning r = resoudre(probleme);

        assertThat(r.placements().size() + r.nonPlaces().size()).isEqualTo(soutenances);
        assertThat(r.placements().size()).isGreaterThanOrEqualTo(soutenances * 9 / 10);
        assertThat(r.dureeMs()).isLessThan(30_000);
    }

    @Test
    void leVerificateurSignaleChaqueContrainteViolee() {
        Map<Long, List<Plage>> dispos = Map.of(
                ALI.id(), List.of(plage("08:00", "09:30")),
                HASSAN.id(), List.of(plage("08:00", "09:30")));
        ProblemePlanning probleme = new ProblemePlanning(List.of(projet(1, ALI), projet(2, FATIME),
                projet(3, EXTERNE)), List.of(C800), List.of(SALLE_A), List.of(ALI, HASSAN, MARIAM), dispos,
                List.of());
        Map<RoleJury, Personne> sansEncadrant = Map.of(RoleJury.PRESIDENT, HASSAN, RoleJury.RAPPORTEUR, HASSAN);
        Map<RoleJury, Personne> avecIntrus = Map.of(RoleJury.ENCADRANT, FATIME, RoleJury.PRESIDENT, HASSAN,
                RoleJury.RAPPORTEUR, EXTERNE);
        ResultatPlanning faux = new ResultatPlanning(List.of(
                new Placement(1, C800.id(), SALLE_A.id(), sansEncadrant),
                new Placement(1, C800.id(), SALLE_A.id(), avecIntrus),
                new Placement(3, C800.id(), SALLE_A.id(), sansEncadrant)), List.of(), 0);

        assertThat(String.join("\n", verificateur.violations(probleme, faux)))
                .contains("C-01 : l'encadrant ne fait pas partie du jury", "C-01 : l'encadrant externe",
                        "C-02", "C-03", "C-04", "C-05", "C-06", "n'est pas dans la liste des jurés autorisés de la filière",
                        "ni placés ni signalés");
    }

    /** Jeu fictif reproductible : 12 enseignants, 4 salles, une semaine de créneaux de 45 min. */
    static ProblemePlanning jeuDeTest(int soutenances, long graine) {
        Random hasard = new Random(graine);
        List<Personne> enseignants = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            enseignants.add(new Personne(i, "Enseignant " + (char) ('A' + i - 1)));
        }
        List<CreneauPlanning> creneaux = new ArrayList<>();
        Reglages semaine = new Reglages(LUNDI, LUNDI.plusDays(4), LocalTime.of(8, 0), LocalTime.of(17, 0), 45,
                Set.of(java.time.DayOfWeek.values()), LocalTime.of(12, 0), LocalTime.of(13, 0));
        long id = 1000;
        for (Plage p : semaine.creneaux()) {
            creneaux.add(new CreneauPlanning(id++, p));
        }
        Map<Long, List<Plage>> dispos = new HashMap<>();
        for (Personne e : enseignants) {
            List<Plage> plages = new ArrayList<>();
            for (int jour = 0; jour < 5; jour++) {
                if (hasard.nextInt(5) > 0) {
                    plages.add(new Plage(LUNDI.plusDays(jour), LocalTime.of(8, 0), LocalTime.of(17, 0)));
                }
            }
            dispos.put(e.id(), plages);
        }
        List<ProjetAPlacer> projets = new ArrayList<>();
        for (int i = 1; i <= soutenances; i++) {
            projets.add(i % 10 == 0 ? new ProjetAPlacer(i, EXTERNE, false)
                    : new ProjetAPlacer(i, enseignants.get(hasard.nextInt(enseignants.size())), true));
        }
        List<SallePlanning> salles = List.of(SALLE_A, SALLE_B, new SallePlanning(102, "Salle C"),
                new SallePlanning(103, "Amphithéâtre"));
        return new ProblemePlanning(projets, creneaux, salles, enseignants, dispos, List.of());
    }
}
