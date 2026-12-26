package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.soutenance.PeriodeDtos.DemandePeriode;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-41 : le responsable de filière génère le planning avec l'algorithme glouton ; les contraintes
 * dures C-01 à C-06 sont respectées, y compris entre filières. US-42 : ou avec Timefold, un seul
 * calcul à la fois pour tout l'INSTA. US-75 : jurés choisis dans la liste des jurés autorisés de la
 * filière, sans laquelle la génération est refusée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlanningControllerTest {

    private static final Set<DayOfWeek> SEMAINE = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private PeriodeService periodes;

    @Autowired
    private SalleRepository salles;

    @Autowired
    private DisponibiliteRepository disponibilites;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private SoutenanceRepository soutenances;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private VerrouPlanning verrou;

    @Autowired
    private PlanningRepository plannings;

    @Autowired
    private ListeJuresRepository listes;

    @MockitoSpyBean
    private SolveurTimefold timefold;

    @Autowired
    private EntityManager em;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur moussa;
    private Utilisateur idriss;
    private Utilisateur externe;
    private Filiere rt;
    private Filiere gl;
    private Salle salleA;
    private Salle salleB;
    private AnneeUniversitaire annee;
    private LocalDate lundi;
    private int etudiantsCrees;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        hawa = enseignant("Ahmat", "Hawa");
        ali = enseignant("Mahamat", "Ali");
        moussa = enseignant("Abakar", "Moussa");
        idriss = enseignant("Saleh", "Idriss");
        externe = utilisateurs.save(new Utilisateur("Adoum", "Khalil", "k.adoum@exemple-telecom.example", "x",
                Role.ENCADRANT_EXTERNE));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        salleA = salles.save(new Salle("Salle A", 30, null));
        salleB = salles.save(new Salle("Salle B", 30, null));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    @Test
    void genereLePlanningAvecLeJuryDuCahierDesChargesEtUnExaminateurPourUnEncadrantExterne() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        projet(rt, externe, "Portail client");

        generer(rt, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("RT"))
                .andExpect(jsonPath("$.projets").value(2))
                .andExpect(jsonPath("$.creneaux").value(2))
                .andExpect(jsonPath("$.planning.algorithme").value("GLOUTON"))
                .andExpect(jsonPath("$.planning.decideur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.planning.soutenances", hasSize(2)))
                .andExpect(jsonPath("$.planning.nonPlacees", hasSize(0)))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Supervision réseau')].jury[*].role",
                        contains("PRESIDENT", "RAPPORTEUR", "ENCADRANT")))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Portail client')].jury[*].role",
                        containsInAnyOrder("PRESIDENT", "RAPPORTEUR", "EXAMINATEUR")))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Portail client')].projet"
                        + ".encadrantExterne", contains(true)));

        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.sallesActives").value(2))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].planning.soutenances", hasSize(2)));
    }

    @Test
    void unEncadrantSansDisponibiliteLaisseSaSoutenanceNonPlaceeAvecLeConstat() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");

        generer(rt, false)
                .andExpect(jsonPath("$.planning.soutenances", hasSize(0)))
                .andExpect(jsonPath("$.planning.nonPlacees[0].projet.sujet").value("Supervision réseau"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].projet.encadrant").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].cause").value("ENCADRANT_INDISPONIBLE"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].blocagePrincipal").value("ENCADRANT_INDISPONIBLE"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].repartition[*].blocage",
                        contains("ENCADRANT_INDISPONIBLE")))
                .andExpect(jsonPath("$.planning.nonPlacees[0].vousEtesEncadrant").value(false))
                .andExpect(jsonPath("$.planning.nonPlacees[0].motif").value(startsWith(
                        "Aucun créneau de la période ne convient avec les données de la génération. Hawa Ahmat, "
                                + "l'encadrant, n'a déclaré aucune disponibilité couvrant un créneau de la période. "
                                + "Sur ")));
    }

    /**
     * US-43 : avec Timefold aussi, le constat est établi sur le planning final ; le responsable qui
     * encadre lui-même le projet se voit proposer ses propres disponibilités.
     */
    @Test
    void avecTimefoldLeConstatDecritLePlanningFinalEtSignaleLEncadrantAppelant() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(ali, moussa, idriss);
        projet(rt, responsable, "Supervision réseau");

        generer(rt, Algorithme.TIMEFOLD, false)
                .andExpect(jsonPath("$.planning.nonPlacees", hasSize(1)))
                .andExpect(jsonPath("$.planning.nonPlacees[0].cause").value("ENCADRANT_INDISPONIBLE"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].repartition[0].blocage").value("ENCADRANT_INDISPONIBLE"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].repartition[0].creneaux").value(2))
                .andExpect(jsonPath("$.planning.nonPlacees[0].vousEtesEncadrant").value(true))
                .andExpect(jsonPath("$.planning.nonPlacees[0].motif").value(
                        "Aucun créneau de la période ne convient avec les données de la génération. Brahim Oumar, "
                                + "l'encadrant, n'a déclaré aucune disponibilité couvrant un créneau de la période. "
                                + "Sur 2 créneaux : encadrant indisponible sur 2."));
        mockMvc.perform(get("/api/plannings").with(role(admin)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].planning.nonPlacees[0].vousEtesEncadrant",
                        contains(false)));
    }

    /** US-43 : un planning généré avant le diagnostic n'a ni cause ni répartition ; son motif s'affiche seul. */
    @Test
    void unPlanningGenereAvantLeDiagnosticGardeSonMotifSeul() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        generer(rt, false).andExpect(jsonPath("$.planning.nonPlacees", hasSize(1)));
        jdbc.update("update soutenance_non_placee set cause = null, repartition = null, motif = ?",
                "Ancien motif du glouton.");
        em.clear();

        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].planning.nonPlacees[0].motif").value("Ancien motif du glouton."))
                .andExpect(jsonPath("$.filieres[0].planning.nonPlacees[0].cause", nullValue()))
                .andExpect(jsonPath("$.filieres[0].planning.nonPlacees[0].blocagePrincipal", nullValue()))
                .andExpect(jsonPath("$.filieres[0].planning.nonPlacees[0].repartition", hasSize(0)));
    }

    @Test
    void lesProjetsAbandonnesNeSontPasPlaces() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        Projet abandonne = projet(rt, hawa, "Messagerie interne");
        em.flush();
        jdbc.update("update projet set etat = 'ABANDONNE' where id = ?", abandonne.getId());
        em.clear();

        generer(rt, false)
                .andExpect(jsonPath("$.projets").value(1))
                .andExpect(jsonPath("$.planning.soutenances[*].projet.sujet", contains("Supervision réseau")))
                .andExpect(jsonPath("$.planning.nonPlacees", hasSize(0)));
    }

    @Test
    void unMessageClairSansCreneauSansProjetOuSansSalle() throws Exception {
        generer(rt, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("Définissez d'abord la période des soutenances de RT")));

        definirPeriode(rt, 45, "08:00", "09:30", false);
        generer(rt, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La filière RT n'a aucun projet à soutenir cette année."));

        projet(rt, hawa, "Supervision réseau");
        salleA.changerActivation(false);
        salleB.changerActivation(false);
        generer(rt, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("Aucune salle n'est active")));
    }

    @Test
    void regenererDemandeUneConfirmation() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        generer(rt, false).andExpect(status().isOk());

        generer(rt, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "La filière RT a déjà un planning brouillon : confirmez pour le remplacer."));
        generer(rt, true).andExpect(status().isOk()).andExpect(jsonPath("$.planning.soutenances", hasSize(1)));
        assertThat(soutenances.count()).isEqualTo(1);
    }

    /**
     * Changer la période d'une filière qui a un planning brouillon : l'écran prévient que le planning
     * sera supprimé, puis la confirmation le supprime, sans erreur de base de données.
     */
    @Test
    void changerLaPeriodeSupprimeLePlanningBrouillonApresConfirmation() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        generer(rt, false).andExpect(status().isOk());

        mockMvc.perform(get("/api/soutenances/periodes").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].soutenancesPlanifiees").value(1));
        redefinirPeriode(false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La filière RT a déjà 2 créneaux et un planning brouillon "
                        + "de 1 soutenances, qui sera supprimé : confirmez pour les remplacer."));
        assertThat(soutenances.count()).isEqualTo(1);

        redefinirPeriode(true).andExpect(status().isOk())
                .andExpect(jsonPath("$.soutenancesPlanifiees", nullValue()));
        assertThat(soutenances.count()).isZero();
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].planning", nullValue()));
    }

    /** RT en créneaux de 45 min et GL en créneaux de 60 min se chevauchent : C-03 sur toutes les filières. */
    @Test
    void unEnseignantDejaJureDansUneAutreFiliereALaMemeHeureNEstPasPrisDeuxFois() throws Exception {
        definirPeriode(gl, 60, "08:00", "09:00", false);
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(gl, hawa, "Gestion de stock");
        projet(rt, hawa, "Supervision réseau");
        generer(gl, false).andExpect(jsonPath("$.planning.soutenances", hasSize(1)));

        // Hawa siège en GL de 8 h à 9 h : les deux créneaux RT (8 h et 8 h 45) chevauchent.
        generer(rt, false)
                .andExpect(jsonPath("$.planning.soutenances", hasSize(0)))
                .andExpect(jsonPath("$.planning.nonPlacees[0].cause").value("ENCADRANT_PRIS_AILLEURS"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].motif").value(containsString(
                        "Hawa Ahmat, l'encadrant, siège déjà dans une autre filière")));
    }

    @Test
    void uneSalleDejaPriseDansUneAutreFiliereALaMemeHeureNEstPasPriseDeuxFois() throws Exception {
        salleB.changerActivation(false);
        definirPeriode(gl, 60, "08:00", "09:00", false);
        definirPeriode(rt, 45, "08:00", "09:30", false);
        Utilisateur fatime = enseignant("Djibrine", "Fatimé");
        Utilisateur khadija = enseignant("Hissein", "Khadija");
        Utilisateur nour = enseignant("Youssouf", "Nour");
        disponibles(hawa, ali, moussa, idriss, fatime, khadija, nour);
        projet(gl, hawa, "Gestion de stock");
        projet(rt, nour, "Supervision réseau");
        generer(gl, false).andExpect(jsonPath("$.planning.soutenances[0].salle").value("Salle A"));

        generer(rt, false)
                .andExpect(jsonPath("$.planning.soutenances", hasSize(0)))
                .andExpect(jsonPath("$.planning.nonPlacees[0].cause").value("SALLES_PRISES_AILLEURS"))
                .andExpect(jsonPath("$.planning.nonPlacees[0].motif").value(containsString(
                        "Toutes les salles actives sont prises par d'autres filières")));
    }

    @Test
    void genereAvecTimefoldEtEnregistreLaQualiteEtLaDureeTotale() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        projet(rt, ali, "Messagerie sécurisée");

        generer(rt, Algorithme.TIMEFOLD, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.algorithme").value("TIMEFOLD"))
                .andExpect(jsonPath("$.planning.soutenances", hasSize(2)))
                .andExpect(jsonPath("$.planning.qualite.total").isNumber())
                .andExpect(jsonPath("$.planning.qualite.equilibre").isNumber());
        assertThat(verrou.enCours()).isEmpty();
    }

    @Test
    void leGloutonEnregistreAussiLaQualiteDuPlanning() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");

        generer(rt, false)
                .andExpect(jsonPath("$.planning.qualite.specialite").value(2))
                .andExpect(jsonPath("$.planning.qualite.total").isNumber());
    }

    @Test
    void unSecondCalculPendantLePremierEstRefuseSansNommerUneFiliereHorsPerimetre() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        VerrouPlanning.Calcul autre = new VerrouPlanning.Calcul(gl.getId(), "GL");
        assertThat(verrou.prendre(autre)).isTrue();
        try {
            generer(rt, false)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "Un autre calcul de planning est en cours : attendez qu'il se termine (moins de 30 s)."));
            mockMvc.perform(get("/api/plannings").with(role(responsable)))
                    .andExpect(jsonPath("$.calculEnCours").value(true))
                    .andExpect(jsonPath("$.filiereEnCalcul").value(nullValue()));
            mockMvc.perform(get("/api/plannings").with(role(admin)))
                    .andExpect(jsonPath("$.filiereEnCalcul").value("GL"));
            generer(gl, false)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Un calcul de planning est déjà en cours pour la filière"
                            + " GL : attendez qu'il se termine (moins de 30 s)."));
        } finally {
            verrou.rendre(autre);
        }
        generer(rt, false).andExpect(status().isOk());
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.calculEnCours").value(false));
    }

    @Test
    void leVerrouEstRenduMemeQuandLeCalculEchoue() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        doThrow(new IllegalStateException("Panne simulée du solveur")).when(timefold).resoudreDepuis(any(), anyLong());

        assertThatThrownBy(() -> generer(rt, Algorithme.TIMEFOLD, false))
                .hasRootCauseMessage("Panne simulée du solveur");

        assertThat(verrou.enCours()).isEmpty();
        generer(rt, false).andExpect(status().isOk());
    }

    @Test
    void unProjetAbandonnePendantLeCalculObligeARelancer() throws Exception {
        Projet abandonne = preparerDeuxProjets();
        pendantLeCalcul("update projet set etat = 'ABANDONNE' where id = ?", abandonne.getId())
                .andExpect(jsonPath("$.detail").value(
                        "La période, les projets ou les salles de RT ont changé pendant le calcul : relancez la génération."));
    }

    @Test
    void unJureDesactivePendantLeCalculObligeARelancer() throws Exception {
        preparerDeuxProjets();
        pendantLeCalcul("update utilisateur set actif = false where id = ?", moussa.getId())
                .andExpect(jsonPath("$.detail").value(PERSONNES_CHANGEES));
    }

    @Test
    void uneDisponibiliteSupprimeePendantLeCalculObligeARelancer() throws Exception {
        preparerDeuxProjets();
        pendantLeCalcul("delete from disponibilite where utilisateur_id = ?", idriss.getId())
                .andExpect(jsonPath("$.detail").value(PERSONNES_CHANGEES));
    }

    private static final String PERSONNES_CHANGEES = "Les jurés autorisés, les encadrants ou les disponibilités ont changé"
            + " pendant le calcul de RT : relancez la génération.";

    private Projet preparerDeuxProjets() {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        Projet second = projet(rt, ali, "Messagerie interne");
        em.flush();
        return second;
    }

    /** Lance Timefold et modifie la base pendant son calcul : la génération doit être refusée. */
    private ResultActions pendantLeCalcul(String sql, Long id) throws Exception {
        doAnswer(appel -> {
            jdbc.update(sql, id);
            em.clear();
            return appel.callRealMethod();
        }).when(timefold).resoudreDepuis(any(), anyLong());

        ResultActions reponse = generer(rt, Algorithme.TIMEFOLD, false).andExpect(status().isConflict());
        assertThat(verrou.enCours()).isEmpty();
        assertThat(plannings.findAll()).isEmpty();
        return reponse;
    }

    @Test
    void leVerrouEstRenduApresUnRefus() throws Exception {
        generer(rt, Algorithme.TIMEFOLD, false).andExpect(status().isConflict());

        assertThat(verrou.enCours()).isEmpty();
    }

    /**
     * Mesure locale de l'US-42 (pas dans la CI) : durée totale de la génération de 100 soutenances
     * avec Timefold, lecture, calcul et enregistrement compris, vue du client.
     * {@code ./mvnw test -Dtest='PlanningControllerTest#dureeTotalePour100Soutenances' -Dmesures=true
     * -Dapp.planning.limite-secondes=25 -Dapp.planning.sans-amelioration-secondes=10}
     */
    @Test
    @EnabledIfSystemProperty(named = "mesures", matches = "true")
    void dureeTotalePour100Soutenances() throws Exception {
        periodes.definir(admin.getId(), rt.getId(), new DemandePeriode(lundi, lundi.plusDays(4),
                LocalTime.of(8, 0), LocalTime.of(17, 0), 45, SEMAINE, LocalTime.of(12, 0), LocalTime.of(13, 0),
                false));
        salles.save(new Salle("Salle C", 30, null));
        salles.save(new Salle("Amphithéâtre", 120, null));
        List<Utilisateur> enseignants = new ArrayList<>(List.of(hawa, ali, moussa, idriss));
        for (int i = 1; i <= 8; i++) {
            enseignants.add(enseignant("Fictif" + i, "Enseignant"));
        }
        for (Utilisateur u : enseignants) {
            for (int jour = 0; jour < 5; jour++) {
                disponibilites.save(new Disponibilite(u, annee, new Plage(lundi.plusDays(jour), LocalTime.of(8, 0),
                        LocalTime.of(17, 0))));
            }
        }
        for (int i = 0; i < 100; i++) {
            projet(rt, enseignants.get(i % enseignants.size()), "Sujet fictif " + i);
        }
        em.flush();
        em.clear();

        long debut = System.nanoTime();
        generer(rt, Algorithme.TIMEFOLD, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances", hasSize(100)));
        long duree = (System.nanoTime() - debut) / 1_000_000;

        Path csv = Path.of("target", "mesures", "duree-totale.csv");
        Files.createDirectories(csv.getParent());
        Files.writeString(csv, "soutenances;algorithme;duree_totale_ms\n100;Timefold;" + duree + "\n");
        System.out.println("Durée totale pour 100 soutenances : " + duree + " ms");
        assertThat(duree).isLessThan(30_000);
    }

    @Test
    void laGenerationEstRefuseeTantQueLaListeDesJuresNEstPasEnregistree() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");

        demanderGeneration(rt, Algorithme.GLOUTON, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Enregistrez d'abord la liste des jurés autorisés de RT"
                        + " (bouton « Jurés autorisés ») : la génération en a besoin."));
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].juresAutorises").value(nullValue()));
        assertThat(plannings.findAll()).isEmpty();

        autoriser(rt, ali, moussa, idriss);
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].juresAutorises").value(3));
        demanderGeneration(rt, Algorithme.GLOUTON, false).andExpect(status().isOk());
    }

    /**
     * US-75 : Hawa encadre un projet sans être jurée autorisée, Fatimé est disponible sans être dans la
     * liste. Hawa siège d'office dans le jury de son projet ; ni l'une ni l'autre n'est présidente,
     * rapporteure ou examinatrice.
     */
    @ParameterizedTest
    @EnumSource(Algorithme.class)
    void seulsLesJuresAutorisesPresidentRapportentOuExaminent(Algorithme algorithme) throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        Utilisateur fatime = enseignant("Djibrine", "Fatimé");
        disponibles(hawa, ali, moussa, idriss, fatime);
        projet(rt, hawa, "Supervision réseau");
        projet(rt, externe, "Portail client");
        autoriser(rt, ali, moussa, idriss);

        demanderGeneration(rt, algorithme, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances", hasSize(2)))
                .andExpect(jsonPath("$.planning.soutenances[*].jury[?(@.role == 'ENCADRANT')].nom",
                        contains("Hawa Ahmat")))
                .andExpect(jsonPath("$.planning.soutenances[*].jury[?(@.role != 'ENCADRANT')].nom",
                        everyItem(in(List.of("Ali Mahamat", "Moussa Abakar", "Idriss Saleh")))))
                .andExpect(jsonPath("$.planning.soutenances[*].jury[?(@.role != 'ENCADRANT')].nom", hasSize(5)));
    }

    @Test
    void unJureDeLaListeDevenuInactifEstIgnoreALaGeneration() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        autoriser(rt, ali, moussa, idriss);
        jdbc.update("update utilisateur set actif = false where id = ?", idriss.getId());
        em.clear();

        generer(rt, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[0].jury[?(@.role != 'ENCADRANT')].nom",
                        containsInAnyOrder("Ali Mahamat", "Moussa Abakar")));
        assertThat(listes.findByFiliereIdAndAnneeId(rt.getId(), annee.getId()).orElseThrow().ids())
                .contains(idriss.getId());
    }

    @Test
    void leBrouillonEstSignaleARegenererSiLaListeChangeVraiment() throws Exception {
        definirPeriode(rt, 45, "08:00", "09:30", false);
        disponibles(hawa, ali, moussa, idriss);
        projet(rt, hawa, "Supervision réseau");
        enregistrerJures(ali, moussa, idriss).andExpect(status().isOk());
        generer(rt, false).andExpect(jsonPath("$.planning.aRegenerer").value(false));

        enregistrerJures(idriss, moussa, ali).andExpect(status().isOk());
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].planning.aRegenerer").value(false));

        enregistrerJures(ali, moussa).andExpect(status().isOk());
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].juresAutorises").value(2))
                .andExpect(jsonPath("$.filieres[0].planning.aRegenerer").value(true));

        generer(rt, true).andExpect(jsonPath("$.planning.aRegenerer").value(false));
    }

    @Test
    void uneListeModifieePendantLeCalculObligeARelancer() throws Exception {
        preparerDeuxProjets();
        autoriser(rt, ali, moussa, idriss, hawa);
        Long liste = listes.findByFiliereIdAndAnneeId(rt.getId(), annee.getId()).orElseThrow().getId();
        doAnswer(appel -> {
            jdbc.update("delete from jure_autorise where liste_id = ? and utilisateur_id = ?", liste, moussa.getId());
            em.clear();
            return appel.callRealMethod();
        }).when(timefold).resoudreDepuis(any(), anyLong());

        generer(rt, Algorithme.TIMEFOLD, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(PERSONNES_CHANGEES));
        assertThat(verrou.enCours()).isEmpty();
        assertThat(plannings.findAll()).isEmpty();
    }

    private ResultActions enregistrerJures(Utilisateur... jures) throws Exception {
        String ids = String.join(",", java.util.Arrays.stream(jures).map(u -> u.getId().toString()).toList());
        return mockMvc.perform(put("/api/plannings/filieres/" + rt.getId() + "/jures").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content("{\"jures\":[" + ids + "]}"));
    }

    @Test
    void horsDeSonPerimetreOuSansLeBonRoleLAccesEstRefuse() throws Exception {
        mockMvc.perform(post("/api/plannings/generer").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + gl.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":false}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/plannings").with(role(hawa))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/plannings")).andExpect(status().isUnauthorized());
    }

    private Utilisateur enseignant(String nom, String prenom) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase().replace('é', 'e') + "." + nom.toLowerCase() + "@insta.example", "x",
                Role.ENSEIGNANT));
    }

    private void definirPeriode(Filiere f, int duree, String debut, String fin, boolean remplacer) {
        periodes.definir(admin.getId(), f.getId(), new DemandePeriode(lundi, lundi, LocalTime.parse(debut),
                LocalTime.parse(fin), duree, SEMAINE, null, null, remplacer));
    }

    private ResultActions redefinirPeriode(boolean remplacer) throws Exception {
        LocalDate mardi = lundi.plusDays(1);
        return mockMvc.perform(put("/api/soutenances/periodes/" + rt.getId()).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dateDebut\":\"" + mardi + "\",\"dateFin\":\"" + mardi + "\",\"heureDebut\":\"08:00\","
                        + "\"heureFin\":\"09:30\",\"dureeMinutes\":45,\"jours\":[\"TUESDAY\"],\"pauseDebut\":null,"
                        + "\"pauseFin\":null,\"remplacer\":" + remplacer + "}"));
    }

    private void disponibles(Utilisateur... personnes) {
        for (Utilisateur u : personnes) {
            disponibilites.save(new Disponibilite(u, annee, new Plage(lundi, LocalTime.of(8, 0),
                    LocalTime.of(12, 0))));
        }
    }

    private Projet projet(Filiere f, Utilisateur encadrant, String titre) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(f), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        Groupe g = groupes.save(GroupesEssai.binome(annee, f, etudiant(), etudiant()));
        return projets.save(new Projet(g, sujets.save(s)));
    }

    private Utilisateur etudiant() {
        etudiantsCrees++;
        return utilisateurs.save(new Utilisateur("Etudiant" + etudiantsCrees, "Fictif",
                "etudiant" + etudiantsCrees + "@insta.example", "x", Role.ETUDIANT));
    }

    private ResultActions generer(Filiere f, boolean remplacer) throws Exception {
        return generer(f, Algorithme.GLOUTON, remplacer);
    }

    /**
     * Génère après avoir enregistré, si elle ne l'est pas, une liste de jurés autorisés qui contient
     * tous les enseignants et responsables actifs : la règle d'avant l'US-75 (H-18).
     */
    private ResultActions generer(Filiere f, Algorithme algorithme, boolean remplacer) throws Exception {
        if (listes.findByFiliereIdAndAnneeId(f.getId(), annee.getId()).isEmpty()) {
            autoriser(f, utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(
                    List.of(Role.ENSEIGNANT, Role.RESPONSABLE)).toArray(Utilisateur[]::new));
        }
        return demanderGeneration(f, algorithme, remplacer);
    }

    private void autoriser(Filiere f, Utilisateur... jures) {
        listes.save(new ListeJures(filieres.getReferenceById(f.getId()), annees.getReferenceById(annee.getId()),
                Set.of(jures), utilisateurs.getReferenceById(admin.getId())));
        em.flush();
    }

    private ResultActions demanderGeneration(Filiere f, Algorithme algorithme, boolean remplacer) throws Exception {
        return mockMvc.perform(post("/api/plannings/generer").with(role(f == rt ? responsable : admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + f.getId() + ",\"algorithme\":\"" + algorithme + "\",\"remplacer\":"
                        + remplacer + "}"));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
