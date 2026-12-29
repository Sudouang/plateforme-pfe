package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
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
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.AnneesArchivees;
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
 * US-44 : le responsable de filière déplace une soutenance d'un planning brouillon ; le serveur
 * refuse tout déplacement qui viole une contrainte dure et n'en nomme une autre filière que si elle
 * fait partie du périmètre de l'appelant.
 *
 * <p>Le scénario, un lundi : en RT (créneaux 8 h 00, 8 h 45, 9 h 30, 10 h 15, jurés autorisés Ali et
 * Moussa), « Annuaire LDAP » d'Idriss, disponible jusqu'à 9 h 30, est placé à 8 h 00 en salle A, puis
 * « Supervision réseau » de Hawa à 8 h 45 en salle A. En GL (créneaux 9 h 30 et 10 h 15), « Portail
 * client » de Youssouf, disponible de 9 h 30 à 10 h 15 seulement, occupe la salle A à 9 h 30, et
 * « Gestion de stock » de Moussa la salle A à 10 h 15.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeplacementControllerTest {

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
    private ListeJuresRepository listes;

    @Autowired
    private CreneauRepository creneaux;

    @Autowired
    private VerrouPlanning verrou;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur moussa;
    private Utilisateur idriss;
    private Filiere rt;
    private Filiere gl;
    private Salle salleA;
    private Salle salleB;
    private AnneeUniversitaire annee;
    private LocalDate lundi;
    private int etudiants;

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

    /** Le scénario décrit en tête de classe ; renvoie l'identifiant du planning de RT. */
    private long scenario() throws Exception {
        periode(rt, "08:00", "11:00");
        periode(gl, "09:30", "11:00");
        Utilisateur youssouf = enseignant("Hassan", "Youssouf");
        Utilisateur yaya = enseignant("Djibrine", "Yaya");
        Utilisateur zara = enseignant("Issa", "Zara");
        disponible(hawa, "08:00", "12:00");
        disponible(ali, "08:00", "12:00");
        disponible(moussa, "08:00", "12:00");
        disponible(idriss, "08:00", "09:30");
        disponible(youssouf, "09:30", "10:15");
        disponible(yaya, "08:00", "12:00");
        disponible(zara, "08:00", "12:00");
        projet(rt, hawa, "Supervision réseau");
        projet(rt, idriss, "Annuaire LDAP");
        projet(gl, youssouf, "Portail client");
        projet(gl, moussa, "Gestion de stock");
        autoriser(rt, ali, moussa);
        autoriser(gl, yaya, zara);
        generer(rt).andExpect(status().isOk());
        generer(gl).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Portail client')].heureDebut",
                        contains("09:30:00")))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Gestion de stock')].heureDebut",
                        contains("10:15:00")));
        String json = mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].planning.soutenances[?(@.projet.sujet == 'Annuaire LDAP')]"
                        + ".heureDebut", contains("08:00:00")))
                .andExpect(jsonPath("$.filieres[0].planning.soutenances[?(@.projet.sujet == 'Supervision réseau')]"
                        + ".heureDebut", contains("08:45:00")))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.filieres[0].planning.id")).longValue();
    }

    /** US-54 : refusé hors de l'année active, accepté dès qu'elle le redevient. */
    @Test
    void unDeplacementEstReserveALAnneeActive() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);
        deplacer(responsable, planning, supervision, "09:30:00", salleB, version).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.NON_ACTIVE)));
        AnneesArchivees.rendreActive(em, jdbc, annee, true);
        deplacer(responsable, planning, supervision, "09:30:00", salleB, version).andExpect(status().isOk());
    }

    @Test
    void unPlanningDUneAnneeArchiveeNeSAjustePlus() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        AnneesArchivees.archiver(em, jdbc, annee, admin);

        deplacer(responsable, planning, supervision, "09:30:00", salleB, version).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.REFUS)));
    }

    @Test
    void lesCasesDonnentLaRaisonDuRefusSansNommerUneFiliereHorsPerimetre() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        String base = "$.creneaux[?(@.heureDebut == '%s')].salles[?(@.nom == '%s')].";

        mockMvc.perform(get(places(planning, supervision)).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").isNumber())
                .andExpect(jsonPath("$.creneaux", hasSize(4)))
                .andExpect(jsonPath(base.formatted("08:45:00", "Salle A") + "actuelle", contains(true)))
                .andExpect(jsonPath(base.formatted("08:45:00", "Salle A") + "possible", contains(true)))
                .andExpect(jsonPath(base.formatted("08:45:00", "Salle B") + "possible", contains(true)))
                .andExpect(jsonPath(base.formatted("08:00:00", "Salle B") + "raison",
                        contains(containsString("siège déjà à cette heure dans la soutenance « Annuaire LDAP »."))))
                .andExpect(jsonPath(base.formatted("09:30:00", "Salle A") + "raison",
                        contains("Salle prise par une autre filière à cette heure.")))
                .andExpect(jsonPath(base.formatted("09:30:00", "Salle B") + "possible", contains(true)))
                .andExpect(jsonPath(base.formatted("10:15:00", "Salle B") + "raison",
                        contains("Moussa Abakar (" + libelleRole(supervision, moussa)
                                + ") siège déjà dans une autre filière à cette heure.")));

        // L'administrateur voit toutes les filières : GL est nommée.
        mockMvc.perform(get(places(planning, supervision)).with(role(admin)))
                .andExpect(jsonPath(base.formatted("09:30:00", "Salle A") + "raison",
                        contains("Salle prise par GL à cette heure.")))
                .andExpect(jsonPath(base.formatted("10:15:00", "Salle B") + "raison",
                        contains(containsString("siège déjà en GL à cette heure."))));

        long annuaire = soutenance(planning, "Annuaire LDAP");
        mockMvc.perform(get(places(planning, annuaire)).with(role(responsable)))
                .andExpect(jsonPath(base.formatted("09:30:00", "Salle B") + "raison",
                        contains("Idriss Saleh (encadrant) n'est pas disponible à cette heure.")));
    }

    @Test
    void leDeplacementGardeLeJuryLaisseUneTraceEtChangeLaVersion() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);

        deplacer(responsable, planning, supervision, "09:30:00", salleB, version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.version").value(greaterThan((int) version)))
                .andExpect(jsonPath("$.planning.ajustements").value(1))
                .andExpect(jsonPath("$.planning.dernierAjustement.auteur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.planning.dernierAjustement.date").isNotEmpty())
                .andExpect(jsonPath("$.planning.qualite.total").isNumber())
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Supervision réseau')].heureDebut",
                        contains("09:30:00")))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Supervision réseau')].salle",
                        contains("Salle B")))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Supervision réseau')].deplacee",
                        contains(true)))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Annuaire LDAP')].deplacee",
                        contains(false)))
                .andExpect(jsonPath("$.planning.soutenances[?(@.projet.sujet == 'Supervision réseau')].jury[2].nom",
                        contains("Hawa Ahmat")));

        assertThat(jdbc.queryForObject("select count(*) from ajustement_soutenance where planning_id = ?",
                Integer.class, planning)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from membre_jury where soutenance_id = ?", Integer.class,
                supervision)).isEqualTo(3);

        // Générer à nouveau avertit que le déplacement sera perdu (H-23).
        mockMvc.perform(post("/api/plannings/generer").with(role(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + rt.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La filière RT a déjà un planning brouillon : confirmez pour le"
                        + " remplacer. L'ajustement fait à la main sera perdu."));
    }

    @Test
    void chaqueContrainteDureVioleeEstRefuseeAvecSaRaison() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long annuaire = soutenance(planning, "Annuaire LDAP");
        long version = version(planning);

        // C-03 : un juré à deux soutenances à la fois, dans la filière puis dans une autre filière.
        deplacer(responsable, planning, supervision, "08:00:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("siège déjà à cette heure dans la soutenance")));
        deplacer(responsable, planning, supervision, "10:15:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("siège déjà dans une autre filière")));
        // C-04 : salle prise par une autre filière.
        deplacer(responsable, planning, supervision, "09:30:00", salleA, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Salle prise par une autre filière à cette heure."));
        // C-05 : encadrant indisponible.
        deplacer(responsable, planning, annuaire, "09:30:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Idriss Saleh (encadrant) n'est pas disponible à cette heure."));
        // Hors de la période de la filière (H-23) : un créneau de GL.
        long creneauGl = creneaux.findAll().stream().filter(c -> c.getPeriode().getFiliere().getId().equals(gl.getId()))
                .findFirst().orElseThrow().getId();
        mockMvc.perform(put(place(planning, supervision)).with(role(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content(corps(creneauGl, salleB.getId(), version)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce créneau n'appartient pas à la période de RT."));
        // Liste des jurés autorisés : Ali n'y est plus.
        autoriser(rt, moussa);
        deplacer(responsable, planning, supervision, "09:30:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(startsWith("Ali Mahamat ("),
                        containsString("n'est plus dans les jurés autorisés de RT."))));

        assertThat(version(planning)).isEqualTo(version);
        assertThat(jdbc.queryForObject("select count(*) from ajustement_soutenance", Integer.class)).isZero();
    }

    @Test
    void reposerUneSoutenanceASaPlaceNeChangeRien() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);

        deplacer(responsable, planning, supervision, "08:45:00", salleA, version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.version").value((int) version))
                .andExpect(jsonPath("$.planning.ajustements").value(0))
                .andExpect(jsonPath("$.planning.dernierAjustement").value(nullValue()));
    }

    @Test
    void laVersionAvanceMemeSiLesPenalitesNeChangentPas() throws Exception {
        periode(rt, "08:00", "09:30");
        disponible(hawa, "08:00", "12:00");
        disponible(ali, "08:00", "12:00");
        disponible(moussa, "08:00", "12:00");
        projet(rt, hawa, "Supervision réseau");
        autoriser(rt, ali, moussa);
        String json = generer(rt).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long planning = ((Number) JsonPath.read(json, "$.planning.id")).longValue();
        long version = version(planning);
        List<Object> qualite = JsonPath.read(json, "$.planning.qualite.*");
        long supervision = soutenance(planning, "Supervision réseau");
        // Une nouvelle requête ouvre une nouvelle transaction : le planning n'y est plus celui que la
        // génération vient d'écrire, comme en production.
        em.clear();

        String apres = deplacer(responsable, planning, supervision, "08:00:00", salleB, version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.version").value(greaterThan((int) version)))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(apres, "$.planning.qualite.*")).isEqualTo(qualite);
    }

    @Test
    void uneVersionDepasseeOuUnPlanningDisparuDemandentDeRecharger() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        deplacer(responsable, planning, supervision, "09:30:00", salleB, version).andExpect(status().isOk());

        deplacer(admin, planning, supervision, "08:45:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(
                        startsWith("Le planning de RT a changé depuis votre affichage (dernier ajustement par "
                                + "Brahim Oumar à "),
                        containsString(") : la page va se recharger."))));

        // La période redéfinie emporte le planning : un message clair au lieu d'un simple 404.
        mockMvc.perform(put("/api/soutenances/periodes/" + rt.getId()).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dateDebut\":\"" + lundi + "\",\"dateFin\":\"" + lundi + "\",\"heureDebut\":\"08:00\","
                        + "\"heureFin\":\"09:30\",\"dureeMinutes\":45,\"jours\":[\"MONDAY\"],\"pauseDebut\":null,"
                        + "\"pauseFin\":null,\"remplacer\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put(place(planning, supervision)).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content(corps(1L, salleB.getId(), version + 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Ce planning n'existe plus : il a été généré à nouveau ou supprimé : la page va se recharger."));
    }

    @Test
    void unPlanningPublieNeSAjustePas() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        em.flush();
        jdbc.update("update soutenance set statut = 'PLANIFIEE' where planning_id = ?", planning);
        em.clear();

        deplacer(responsable, planning, supervision, "09:30:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le planning de RT est publié : seul un brouillon s'ajuste."));
    }

    @Test
    void horsDeSonPerimetreOuSansLeBonRoleLAccesEstRefuse() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        List<Number> ids = JsonPath.read(mockMvc.perform(get("/api/plannings").with(role(admin)))
                .andReturn().getResponse().getContentAsString(), "$.filieres[?(@.code == 'GL')].planning.id");
        long planningGl = ids.getFirst().longValue();
        long portail = soutenance(planningGl, "Portail client");

        mockMvc.perform(get(places(planningGl, portail)).with(role(responsable))).andExpect(status().isNotFound());
        mockMvc.perform(put(place(planningGl, portail)).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content(corps(1L, salleB.getId(), 0)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(places(planning, supervision)).with(role(hawa))).andExpect(status().isForbidden());
        mockMvc.perform(put(place(planning, supervision)).with(role(hawa))
                .contentType(MediaType.APPLICATION_JSON).content(corps(1L, salleB.getId(), 0)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(places(planning, supervision))).andExpect(status().isUnauthorized());
        // Une soutenance d'un autre planning n'est pas dans celui-ci.
        mockMvc.perform(get(places(planning, portail)).with(role(responsable)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Cette soutenance n'est plus dans le planning : la page va se recharger."));
    }

    /**
     * Précision C : un déplacement attend brièvement le verrou au lieu d'être refusé, et il n'est
     * jamais annoncé comme un calcul.
     */
    @Test
    void unDeplacementAttendUnAutreAjustementSansAnnoncerDeCalcul() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);

        assertThat(verrou.prendreAjustement()).isTrue();
        mockMvc.perform(get("/api/plannings").with(role(admin)))
                .andExpect(jsonPath("$.calculEnCours").value(false))
                .andExpect(jsonPath("$.filiereEnCalcul").value(nullValue()));
        CompletableFuture<Void> liberation = CompletableFuture.runAsync(verrou::rendreAjustement,
                CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS));

        deplacer(responsable, planning, supervision, "09:30:00", salleB, version).andExpect(status().isOk());
        liberation.join();
        assertThat(verrou.prendreAjustement()).isTrue();
        verrou.rendreAjustement();
    }

    /** Un ajustement qui garde le verrou au-delà de l'attente bornée : refus, sans parler de calcul. */
    @Test
    void unAjustementTropLongFaitRefuserLeSuivant() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        assertThat(verrou.prendreAjustement()).isTrue();
        try {
            deplacer(responsable, planning, supervision, "09:30:00", salleB, version)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "Un autre ajustement de planning est en cours : réessayez dans un instant."));
        } finally {
            verrou.rendreAjustement();
        }
    }

    /** Une salle désactivée depuis la génération reste dans la grille si elle sert, mais ne reçoit plus rien. */
    @Test
    void uneSalleDesactiveeNeRecoitPlusDeSoutenance() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        salleA.changerActivation(false);
        salleB.changerActivation(false);
        em.flush();
        String base = "$.creneaux[?(@.heureDebut == '%s')].salles[?(@.nom == '%s')].";

        mockMvc.perform(get(places(planning, supervision)).with(role(responsable)))
                .andExpect(jsonPath("$.creneaux[0].salles[*].nom", contains("Salle A")))
                .andExpect(jsonPath(base.formatted("08:45:00", "Salle A") + "actuelle", contains(true)))
                .andExpect(jsonPath(base.formatted("09:30:00", "Salle A") + "raison",
                        contains("Cette salle n'est plus active.")));
        deplacer(responsable, planning, supervision, "09:30:00", salleB, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette salle n'est plus active."));
    }

    /** Pendant une génération, un déplacement est refusé avec le message du calcul en cours. */
    @Test
    void pendantUneGenerationLeDeplacementEstRefuse() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        VerrouPlanning.Calcul calcul = new VerrouPlanning.Calcul(gl.getId(), "GL");
        assertThat(verrou.prendre(calcul)).isTrue();
        try {
            deplacer(responsable, planning, supervision, "09:30:00", salleB, version(planning))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "Un autre calcul de planning est en cours : attendez qu'il se termine (moins de 30 s)."));
        } finally {
            verrou.rendre(calcul);
        }
        assertThat(verrou.enCours()).isEmpty();
    }

    /** Une génération attend la fin d'un déplacement au lieu d'être refusée. */
    @Test
    void uneGenerationAttendLaFinDUnDeplacement() {
        assertThat(verrou.prendreAjustement()).isTrue();
        CompletableFuture.runAsync(verrou::rendreAjustement,
                CompletableFuture.delayedExecutor(200, TimeUnit.MILLISECONDS));
        VerrouPlanning.Calcul calcul = new VerrouPlanning.Calcul(rt.getId(), "RT");
        assertThat(verrou.prendre(calcul)).isTrue();
        assertThat(verrou.enCours()).contains(calcul);
        verrou.rendre(calcul);
        assertThat(verrou.enCours()).isEmpty();
    }

    // --- Outils ---

    private ResultActions deplacer(Utilisateur qui, long planning, long soutenance, String heure, Salle salle,
            long version) throws Exception {
        long creneau = creneaux.findAll().stream()
                .filter(c -> c.getPeriode().getFiliere().getId().equals(rt.getId())
                        && c.getHeureDebut().equals(LocalTime.parse(heure)))
                .findFirst().orElseThrow().getId();
        return mockMvc.perform(put(place(planning, soutenance)).with(role(qui))
                .contentType(MediaType.APPLICATION_JSON).content(corps(creneau, salle.getId(), version)));
    }

    private static String corps(long creneau, long salle, long version) {
        return "{\"creneauId\":" + creneau + ",\"salleId\":" + salle + ",\"version\":" + version + "}";
    }

    private static String places(long planning, long soutenance) {
        return "/api/plannings/" + planning + "/soutenances/" + soutenance + "/places";
    }

    private static String place(long planning, long soutenance) {
        return "/api/plannings/" + planning + "/soutenances/" + soutenance + "/place";
    }

    private long version(long planning) {
        em.flush();
        return jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
    }

    private long soutenance(long planning, String sujet) {
        em.flush();
        return jdbc.queryForObject("select s.id from soutenance s join projet p on p.id = s.projet_id"
                + " join sujet su on su.id = p.sujet_id where s.planning_id = ? and su.titre = ?", Long.class,
                planning, sujet);
    }

    /** Le libellé du rôle de cette personne dans le jury de la soutenance. */
    private String libelleRole(long soutenance, Utilisateur u) {
        String r = jdbc.queryForObject("select role from membre_jury where soutenance_id = ? and utilisateur_id = ?",
                String.class, soutenance, u.getId());
        return ControleAjustement.libelle(RoleJury.valueOf(r));
    }

    private Utilisateur enseignant(String nom, String prenom) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", Role.ENSEIGNANT));
    }

    private void periode(Filiere f, String debut, String fin) {
        periodes.definir(admin.getId(), f.getId(), new DemandePeriode(lundi, lundi, LocalTime.parse(debut),
                LocalTime.parse(fin), 45, SEMAINE, null, null, false));
    }

    private void disponible(Utilisateur u, String debut, String fin) {
        disponibilites.save(new Disponibilite(u, annee, new Plage(lundi, LocalTime.parse(debut),
                LocalTime.parse(fin))));
    }

    private void projet(Filiere f, Utilisateur encadrant, String titre) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(f), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, f, etudiant(), etudiant())), sujets.save(s)));
    }

    private Utilisateur etudiant() {
        etudiants++;
        return utilisateurs.save(new Utilisateur("Etudiant" + etudiants, "Fictif",
                "etudiant" + etudiants + "@insta.example", "x", Role.ETUDIANT));
    }

    /** Enregistre ou remplace la liste des jurés autorisés de la filière. */
    private void autoriser(Filiere f, Utilisateur... jures) {
        listes.findByFiliereIdAndAnneeId(f.getId(), annee.getId()).ifPresent(l -> {
            listes.delete(l);
            em.flush();
        });
        listes.save(new ListeJures(filieres.getReferenceById(f.getId()), annees.getReferenceById(annee.getId()),
                Set.of(jures), utilisateurs.getReferenceById(admin.getId())));
        em.flush();
    }

    private ResultActions generer(Filiere f) throws Exception {
        return mockMvc.perform(post("/api/plannings/generer").with(role(f == rt ? responsable : admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + f.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":false}"));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
