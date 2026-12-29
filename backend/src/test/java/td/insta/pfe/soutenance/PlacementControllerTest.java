package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
 * US-77 : le responsable de filière place à la main une soutenance non placée d'un planning
 * brouillon, avec un jury proposé selon la règle du glouton et modifiable (H-25).
 *
 * <p>Le scénario, un lundi, sur trois créneaux (8 h 00, 8 h 45, 9 h 30) et trois salles : GL est
 * généré d'abord, et « Portail client » de Youssouf y occupe la salle A, Kaltouma et Mariam à 8 h 00.
 * En RT, « Supervision réseau » de Hawa et « Capteurs » de Moussa ne sont pas placés, faute de
 * disponibilités de leurs encadrants ; « Annuaire LDAP » d'Idriss est placé à 8 h 00 en salle B, avec
 * Achta et Ali. Après la génération, Hawa déclare 8 h 00 et 9 h 30, et Moussa toute la matinée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PlacementControllerTest {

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
    private VerrouPlanning verrou;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur hawa;
    private Utilisateur idriss;
    private Utilisateur fatime;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur moussa;
    private Utilisateur achta;
    private Utilisateur ali;
    private Utilisateur yaya;
    private List<Utilisateur> juresRt;
    private Filiere rt;
    private Filiere gl;
    private AnneeUniversitaire annee;
    private LocalDate lundi;
    private Map<String, Long> creneaux;
    private Map<String, Long> sallesParNom;
    private int etudiants;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        hawa = enseignant("Ahmat", "Hawa");
        idriss = enseignant("Saleh", "Idriss");
        fatime = enseignant("Oumar", "Fatime");
        kaltouma = enseignant("Djibrine", "Kaltouma");
        mariam = enseignant("Moussa", "Mariam");
        moussa = enseignant("Abakar", "Moussa");
        achta = enseignant("Adoum", "Achta");
        ali = enseignant("Mahamat", "Ali");
        yaya = enseignant("Djibrine", "Yaya");
        juresRt = new ArrayList<>(List.of(ali, moussa, yaya, enseignant("Issa", "Zara"),
                enseignant("Hassan", "Zakaria"), achta));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        sallesParNom = new LinkedHashMap<>();
        for (String nom : List.of("Salle A", "Salle B", "Salle C")) {
            sallesParNom.put(nom, salles.save(new Salle(nom, 30, null)).getId());
        }
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    /** Le scénario décrit en tête de classe ; renvoie l'identifiant du planning de RT. */
    private long scenario() throws Exception {
        periode(rt);
        periode(gl);
        Utilisateur youssouf = enseignant("Hassan", "Youssouf");
        Stream.concat(Stream.of(idriss, kaltouma, mariam, youssouf),
                juresRt.stream().filter(u -> u != moussa)).forEach(u -> disponible(u, "08:00", "12:00"));
        projet(gl, youssouf, "Portail client");
        autoriser(gl, kaltouma, mariam);
        generer(gl).andExpect(status().isOk()).andExpect(jsonPath("$.planning.soutenances", hasSize(1)));
        projet(rt, hawa, "Supervision réseau");
        projet(rt, idriss, "Annuaire LDAP");
        projet(rt, moussa, "Capteurs");
        autoriser(rt, rtEt(fatime, kaltouma));
        String json = generer(rt).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[*].projet.sujet", contains("Annuaire LDAP")))
                .andExpect(jsonPath("$.planning.nonPlacees", hasSize(2)))
                .andReturn().getResponse().getContentAsString();
        disponible(hawa, "08:00", "08:45");
        disponible(hawa, "09:30", "10:15");
        disponible(moussa, "08:00", "12:00");
        creneaux = jdbc.queryForList("select c.id, c.heure_debut from creneau c join periode_soutenance p"
                + " on p.id = c.periode_id where p.filiere_id = ?", rt.getId()).stream()
                .collect(Collectors.toMap(r -> r.get("heure_debut").toString().substring(0, 5),
                        r -> ((Number) r.get("id")).longValue()));
        // Une nouvelle requête ouvre une nouvelle transaction, comme en production.
        em.flush();
        em.clear();
        return ((Number) JsonPath.read(json, "$.planning.id")).longValue();
    }

    /** US-54 : refusé hors de l'année active, accepté dès qu'elle le redevient. */
    @Test
    void unPlacementEstReserveALAnneeActive() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        Map<String, Long> jury = Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId());
        AnneesArchivees.rendreActive(em, jdbc, annee, false);
        placer(responsable, planning, supervision, "09:30", "Salle A", jury, version).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.NON_ACTIVE)));
        AnneesArchivees.rendreActive(em, jdbc, annee, true);
        placer(responsable, planning, supervision, "09:30", "Salle A", jury, version).andExpect(status().isOk());
    }

    @Test
    void unProjetDUneAnneeArchiveeNeSePlacePlus() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        AnneesArchivees.archiver(em, jdbc, annee, admin);

        placer(responsable, planning, supervision, "09:30", "Salle A",
                Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.REFUS)));
    }

    @Test
    void lesPlacesDonnentLaRaisonDeChaqueRefusSansNommerUneFiliereHorsPerimetre() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        String salle = "$.creneaux[?(@.heureDebut == '%s')].salles[?(@.nom == '%s')].";

        mockMvc.perform(get(places(planning, supervision)).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projetId").value((int) supervision))
                .andExpect(jsonPath("$.version").isNumber())
                .andExpect(jsonPath("$.creneaux[*].heureDebut", contains("08:00:00", "08:45:00", "09:30:00")))
                .andExpect(jsonPath(salle.formatted("08:00:00", "Salle A") + "raison",
                        contains("Salle prise par une autre filière à cette heure.")))
                .andExpect(jsonPath(salle.formatted("08:00:00", "Salle B") + "raison",
                        contains("Salle occupée par la soutenance « Annuaire LDAP » : déplacez-la d'abord.")))
                .andExpect(jsonPath(salle.formatted("08:00:00", "Salle C") + "possible", contains(true)))
                .andExpect(jsonPath("$.creneaux[1].salles[*].raison",
                        everyItem(containsString("Hawa Ahmat (encadrant) n'est pas disponible à cette heure."))))
                .andExpect(jsonPath("$.creneaux[2].salles[*].possible", contains(true, true, true)))
                .andExpect(jsonPath("$.creneaux[*].salles[*].actuelle", everyItem(is(false))));

        mockMvc.perform(get(places(planning, supervision)).with(role(admin)))
                .andExpect(jsonPath(salle.formatted("08:00:00", "Salle A") + "raison",
                        contains("Salle prise par GL à cette heure.")));

        // Avec une liste réduite, il manque un juré à 9 h 30 : Fatime n'a pas de disponibilité.
        autoriser(rt, fatime, ali);
        mockMvc.perform(get(places(planning, supervision)).with(role(responsable)))
                .andExpect(jsonPath("$.creneaux[2].salles[*].raison", everyItem(is(
                        "Jurés insuffisants à cette heure : il faut 2 jurés autorisés disponibles et libres en plus"
                                + " de l'encadrant ; 1 seulement l'est (Ali Mahamat)."))));
    }

    @Test
    void laPropositionSuitLaRegleDuGloutonSansCompterLesProjetsAbandonnes() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        String a930 = "creneauId=" + creneaux.get("09:30") + "&salleId=" + sallesParNom.get("Salle A");

        // Moussa encadre « Capteurs », non placé : sa charge est de 1, comme Achta et Ali qui siègent.
        mockMvc.perform(get(jury(planning, supervision) + "?" + a930).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membres[*].role", contains("ENCADRANT", "PRESIDENT", "RAPPORTEUR")))
                .andExpect(jsonPath("$.membres[0].utilisateurId").value(hawa.getId().intValue()))
                .andExpect(jsonPath("$.membres[0].dOffice").value(true))
                .andExpect(jsonPath("$.membres[1].nom").value("Kaltouma Djibrine"))
                .andExpect(jsonPath("$.membres[2].nom").value("Yaya Djibrine"))
                .andExpect(jsonPath("$.jures[*].nom", contains("Kaltouma Djibrine", "Yaya Djibrine",
                        "Zakaria Hassan", "Zara Issa", "Achta Adoum", "Ali Mahamat", "Moussa Abakar",
                        "Fatime Oumar")))
                .andExpect(jsonPath("$.jures[4].jurys").value(1))
                .andExpect(jsonPath("$.jures[7].possible").value(false))
                .andExpect(jsonPath("$.jures[7].raison").value("Fatime Oumar n'est pas disponible à cette heure."));

        // « Capteurs » abandonné ne compte plus dans la charge de Moussa, qui devient rapporteur.
        abandonner("Capteurs");
        mockMvc.perform(get(jury(planning, supervision) + "?" + a930).with(role(responsable)))
                .andExpect(jsonPath("$.membres[2].nom").value("Moussa Abakar"));

        // Une place refusée n'a pas de proposition : la raison est donnée.
        mockMvc.perform(get(jury(planning, supervision) + "?creneauId=" + creneaux.get("08:45") + "&salleId="
                + sallesParNom.get("Salle A")).with(role(responsable)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Hawa Ahmat (encadrant) n'est pas disponible à cette heure."));
    }

    @Test
    void lePlacementCreeLaSoutenanceRetireLeConstatEtLaisseUneTrace() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);

        placer(responsable, planning, supervision, "09:30", "Salle A",
                Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances", hasSize(2)))
                .andExpect(jsonPath("$.planning.nonPlacees[*].projet.sujet", contains("Capteurs")))
                .andExpect(jsonPath("$.planning.ajustements").value(1))
                .andExpect(jsonPath("$.planning.placements").value(1))
                .andExpect(jsonPath("$.planning.deplacements").value(0))
                .andExpect(jsonPath("$.planning.version").value(greaterThan((int) version)))
                .andExpect(jsonPath(sout("Supervision réseau") + ".heureDebut", contains("09:30:00")))
                .andExpect(jsonPath(sout("Supervision réseau") + ".salle", contains("Salle A")))
                .andExpect(jsonPath(sout("Supervision réseau") + ".placeeALaMain", contains(true)))
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[*].nom",
                        contains("Kaltouma Djibrine", "Yaya Djibrine", "Hawa Ahmat")))
                .andExpect(jsonPath(sout("Annuaire LDAP") + ".placeeALaMain", contains(false)))
                .andExpect(jsonPath("$.planning.qualite.total").isNumber());

        em.flush();
        Map<String, Object> trace = jdbc.queryForMap("select * from ajustement_soutenance where planning_id = ?",
                planning);
        assertThat(trace.get("type")).isEqualTo("PLACEMENT");
        assertThat(trace.get("ancien_creneau_id")).isNull();
        assertThat(((Number) trace.get("nouveau_creneau_id")).longValue()).isEqualTo(creneaux.get("09:30"));
        assertThat(((Number) trace.get("nouvelle_salle_id")).longValue()).isEqualTo(sallesParNom.get("Salle A"));
        assertThat(((Number) trace.get("auteur_id")).longValue()).isEqualTo(responsable.getId());
        assertThat(jdbc.queryForObject("select count(*) from soutenance_non_placee where projet_id = ?",
                Integer.class, supervision)).isZero();
    }

    @Test
    void unJuryMalFormeEstRefuse() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        Long k = kaltouma.getId();

        refuse400(planning, supervision, Map.of("PRESIDENT", k), version, "Jury incomplet : il manque le rapporteur.");
        refuse400(planning, supervision, Map.of("PRESIDENT", k, "RAPPORTEUR", k), version,
                "Une même personne ne peut pas tenir deux rôles dans un jury.");
        refuse400(planning, supervision, Map.of("PRESIDENT", k, "RAPPORTEUR", yaya.getId(), "EXAMINATEUR",
                ali.getId()), version, "Ce jury n'a pas d'examinateur : l'encadrant du projet est de l'INSTA.");
        refuse400(planning, supervision, Map.of("PRESIDENT", k, "RAPPORTEUR", yaya.getId(), "ENCADRANT",
                hawa.getId()), version, "L'encadrant interne siège d'office : il ne se choisit pas.");
        refuse400(planning, supervision, Map.of("PRESIDENT", k, "JUGE", yaya.getId()), version,
                "Rôle de jury inconnu : « JUGE ».");
        refuse400(planning, supervision, Map.of("PRESIDENT", hawa.getId(), "RAPPORTEUR", yaya.getId()), version,
                "L'encadrant siège d'office : il ne peut pas tenir aussi un autre rôle.");
        assertThat(version(planning)).isEqualTo(version);
    }

    @Test
    void unJureHorsListeIndisponibleOuPrisEstRefuse() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);

        placer(responsable, planning, supervision, "09:30", "Salle A",
                Map.of("PRESIDENT", fatime.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Fatime Oumar n'est pas disponible à cette heure."));
        placer(responsable, planning, supervision, "09:30", "Salle A",
                Map.of("PRESIDENT", idriss.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Idriss Saleh n'est pas dans les jurés autorisés actifs de RT."));
        placer(responsable, planning, supervision, "08:00", "Salle C",
                Map.of("PRESIDENT", achta.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Achta Adoum siège déjà à cette heure dans la soutenance « Annuaire LDAP »."));
        placer(responsable, planning, supervision, "08:00", "Salle A",
                Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Salle prise par une autre filière à cette heure."));
        placer(responsable, planning, supervision, "08:45", "Salle A",
                Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Hawa Ahmat (encadrant) n'est pas disponible à cette heure."));
        assertThat(version(planning)).isEqualTo(version);
    }

    /** Deux personnes placent la même soutenance : la seconde apprend qui l'a fait, et la page se recharge. */
    @Test
    void leDoublePlacementNeReussitQuUneFois() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        Map<String, Long> jury = Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId());

        placer(responsable, planning, supervision, "09:30", "Salle A", jury, version).andExpect(status().isOk());
        em.flush();
        em.clear();
        placer(admin, planning, supervision, "09:30", "Salle B", jury, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(
                        startsWith("« Supervision réseau » vient d'être placée par Brahim Oumar à "),
                        containsString(" : la page va se recharger."))));
        mockMvc.perform(get(places(planning, supervision)).with(role(admin))).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("select count(*) from soutenance where projet_id = ?", Integer.class,
                supervision)).isEqualTo(1);
    }

    @Test
    void unProjetAbandonneNeSePlacePas() throws Exception {
        long planning = scenario();
        long capteurs = projet("Capteurs");
        abandonner("Capteurs");
        String message = "Le projet « Capteurs » a été abandonné depuis la génération : sa soutenance ne se place pas.";

        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].planning.nonPlacees[?(@.projet.sujet == "
                        + "'Capteurs')].abandonne", contains(true)));
        mockMvc.perform(get(places(planning, capteurs)).with(role(responsable)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(message));
        placer(responsable, planning, capteurs, "09:30", "Salle A",
                Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version(planning))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(message));
    }

    /** H-17 : avec un encadrant externe, un examinateur de l'INSTA prend la troisième place. */
    @Test
    void unProjetDEncadrantExterneRecoitUnExaminateur() throws Exception {
        periode(rt);
        Stream.of(idriss, ali, yaya, kaltouma).forEach(u -> disponible(u, "08:00", "12:00"));
        Utilisateur externe = utilisateurs.save(new Utilisateur("Telecom", "Abdel", "abdel@exemple-telecom.example",
                "x", Role.ENCADRANT_EXTERNE));
        projet(rt, idriss, "Annuaire LDAP");
        projet(rt, externe, "Passerelle IoT");
        // Deux jurés seulement : l'externe, qui en demande trois, n'est pas placé.
        autoriser(rt, ali, yaya);
        String json = generer(rt).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.nonPlacees[*].projet.sujet", contains("Passerelle IoT")))
                .andReturn().getResponse().getContentAsString();
        long planning = ((Number) JsonPath.read(json, "$.planning.id")).longValue();
        em.flush();
        em.clear();
        long passerelle = projet("Passerelle IoT");
        autoriser(rt, ali, yaya, kaltouma);
        creneaux = jdbc.queryForList("select c.id, c.heure_debut from creneau c join periode_soutenance p"
                + " on p.id = c.periode_id where p.filiere_id = ?", rt.getId()).stream()
                .collect(Collectors.toMap(r -> r.get("heure_debut").toString().substring(0, 5),
                        r -> ((Number) r.get("id")).longValue()));
        mockMvc.perform(get(jury(planning, passerelle) + "?creneauId=" + creneaux.get("08:45") + "&salleId="
                + sallesParNom.get("Salle A")).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membres[*].role", contains("PRESIDENT", "RAPPORTEUR", "EXAMINATEUR")))
                .andExpect(jsonPath("$.membres[*].dOffice", contains(false, false, false)));
        refuse400(planning, passerelle, Map.of("PRESIDENT", ali.getId(), "RAPPORTEUR", yaya.getId()),
                version(planning), "Jury incomplet : il manque l'examinateur.");
        placer(responsable, planning, passerelle, "08:45", "Salle A", Map.of("PRESIDENT", ali.getId(),
                "RAPPORTEUR", yaya.getId(), "EXAMINATEUR", kaltouma.getId()), version(planning))
                .andExpect(status().isOk())
                .andExpect(jsonPath(sout("Passerelle IoT") + ".jury[*].role",
                        contains("PRESIDENT", "RAPPORTEUR", "EXAMINATEUR")));
    }

    @Test
    void versionDepasseePlanningPublieEtAccesSontRefuses() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long capteurs = projet("Capteurs");
        long version = version(planning);
        placer(responsable, planning, supervision, "09:30", "Salle A",
                Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version).andExpect(status().isOk());

        placer(admin, planning, capteurs, "09:30", "Salle B",
                Map.of("PRESIDENT", achta.getId(), "RAPPORTEUR", ali.getId()), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(
                        startsWith("Le planning de RT a changé depuis votre affichage (dernier ajustement par "
                                + "Brahim Oumar à "),
                        containsString(") : la page va se recharger."))));

        mockMvc.perform(get(places(planning, capteurs)).with(role(hawa))).andExpect(status().isForbidden());
        placer(hawa, planning, capteurs, "09:30", "Salle B", Map.of(), 0).andExpect(status().isForbidden());
        List<Number> ids = JsonPath.read(mockMvc.perform(get("/api/plannings").with(role(admin)))
                .andReturn().getResponse().getContentAsString(), "$.filieres[?(@.code == 'GL')].planning.id");
        mockMvc.perform(get(places(ids.getFirst().longValue(), capteurs)).with(role(responsable)))
                .andExpect(status().isNotFound());

        em.flush();
        jdbc.update("update soutenance set statut = 'PLANIFIEE' where planning_id = ?", planning);
        em.clear();
        placer(responsable, planning, capteurs, "09:30", "Salle B",
                Map.of("PRESIDENT", achta.getId(), "RAPPORTEUR", ali.getId()), version(planning))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le planning de RT est publié : seul un brouillon s'ajuste."));
    }

    /** Pendant une génération, le placement est refusé avec le message du calcul en cours. */
    @Test
    void pendantUneGenerationLePlacementEstRefuse() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        VerrouPlanning.Calcul calcul = new VerrouPlanning.Calcul(gl.getId(), "GL");
        assertThat(verrou.prendre(calcul)).isTrue();
        try {
            placer(responsable, planning, supervision, "09:30", "Salle A",
                    Map.of("PRESIDENT", kaltouma.getId(), "RAPPORTEUR", yaya.getId()), version(planning))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "Un autre calcul de planning est en cours : attendez qu'il se termine (moins de 30 s)."));
        } finally {
            verrou.rendre(calcul);
        }
    }

    /** Le projet est lu tel qu'il est : si son encadrant a changé, c'est le nouvel encadrant qui siège. */
    @Test
    void lEncadrantActuelSiegeDOffice() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        Utilisateur nadia = enseignant("Brahim", "Nadia");
        disponible(nadia, "08:00", "12:00");
        Projet p = projets.findById(supervision).orElseThrow();
        Sujet s = new Sujet(nadia, annee, new Sujet.Contenu("Supervision réseau", "Une description", "Des objectifs",
                null, "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        p.changerSujet(sujets.save(s));
        em.flush();
        em.clear();

        mockMvc.perform(get(jury(planning, supervision) + "?creneauId=" + creneaux.get("08:45") + "&salleId="
                + sallesParNom.get("Salle A")).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membres[0].nom").value("Nadia Brahim"))
                .andExpect(jsonPath("$.membres[0].role").value("ENCADRANT"))
                .andExpect(jsonPath("$.jures[?(@.nom == 'Nadia Brahim')]", hasSize(0)));
    }

    // --- Outils ---

    private ResultActions placer(Utilisateur qui, long planning, long projet, String heure, String salle,
            Map<String, Long> jury, long version) throws Exception {
        String membres = jury.entrySet().stream().map(e -> "\"" + e.getKey() + "\":" + e.getValue())
                .collect(Collectors.joining(","));
        Long creneau = creneaux == null ? Long.valueOf(0) : creneaux.getOrDefault(heure, 0L);
        return mockMvc.perform(post("/api/plannings/" + planning + "/non-placees/" + projet + "/placement")
                .with(role(qui)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"creneauId\":" + creneau + ",\"salleId\":" + sallesParNom.get(salle) + ",\"jury\":{"
                        + membres + "},\"version\":" + version + "}"));
    }

    private void refuse400(long planning, long projet, Map<String, Long> jury, long version, String message)
            throws Exception {
        placer(responsable, planning, projet, "09:30", "Salle A", jury, version)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(message));
    }

    private static String places(long planning, long projet) {
        return "/api/plannings/" + planning + "/non-placees/" + projet + "/places";
    }

    private static String jury(long planning, long projet) {
        return "/api/plannings/" + planning + "/non-placees/" + projet + "/jury";
    }

    private static String sout(String sujet) {
        return "$.planning.soutenances[?(@.projet.sujet == '" + sujet + "')]";
    }

    /** Les jurés de RT, plus ceux donnés. */
    private Utilisateur[] rtEt(Utilisateur... autres) {
        return Stream.concat(juresRt.stream(), Stream.of(autres)).toArray(Utilisateur[]::new);
    }

    private long projet(String sujet) {
        em.flush();
        return jdbc.queryForObject("select p.id from projet p join sujet s on s.id = p.sujet_id where s.titre = ?"
                + " order by p.id limit 1", Long.class, sujet);
    }

    private void abandonner(String sujet) {
        long id = projet(sujet);
        jdbc.update("update projet set etat = 'ABANDONNE' where id = ?", id);
        em.clear();
    }

    private long version(long planning) {
        em.flush();
        return jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
    }

    private Utilisateur enseignant(String nom, String prenom) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", Role.ENSEIGNANT));
    }

    private void periode(Filiere f) {
        periodes.definir(admin.getId(), f.getId(), new DemandePeriode(lundi, lundi, LocalTime.parse("08:00"),
                LocalTime.parse("10:15"), 45, SEMAINE, null, null, false));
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
