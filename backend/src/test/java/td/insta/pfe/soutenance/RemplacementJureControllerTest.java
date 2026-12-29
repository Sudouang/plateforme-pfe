package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * US-76 : le responsable de filière remplace un membre du jury d'une soutenance d'un planning
 * brouillon, ou échange deux rôles (H-24). Seule la personne qui entre est contrôlée ; les
 * violations déjà présentes ne bloquent pas.
 *
 * <p>Le scénario, un lundi, sur un seul créneau (8 h 00) et trois salles : GL est généré d'abord, et
 * « Portail client » de Youssouf y occupe Kaltouma et Mariam. En RT, « Supervision réseau » de Hawa
 * et « Annuaire LDAP » d'Idriss sont placés tous deux à 8 h 00 ; leurs présidents et rapporteurs
 * viennent de la liste Ali, Moussa, Yaya, Zara, Zakaria, Achta, Fatime (sans disponibilité) et
 * Kaltouma (prise en GL) : deux jurés restent libres.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RemplacementJureControllerTest {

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
    private List<Utilisateur> juresRt;
    private Filiere rt;
    private Filiere gl;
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
        idriss = enseignant("Saleh", "Idriss");
        fatime = enseignant("Oumar", "Fatime");
        kaltouma = enseignant("Djibrine", "Kaltouma");
        mariam = enseignant("Moussa", "Mariam");
        juresRt = new ArrayList<>(List.of(enseignant("Mahamat", "Ali"), enseignant("Abakar", "Moussa"),
                enseignant("Djibrine", "Yaya"), enseignant("Issa", "Zara"), enseignant("Hassan", "Zakaria"),
                enseignant("Adoum", "Achta")));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        salles.save(new Salle("Salle A", 30, null));
        salles.save(new Salle("Salle B", 30, null));
        salles.save(new Salle("Salle C", 30, null));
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
        Stream.concat(Stream.of(hawa, idriss, kaltouma, mariam, youssouf), juresRt.stream())
                .forEach(this::disponible);
        projet(gl, youssouf, "Portail client");
        autoriser(gl, kaltouma, mariam);
        generer(gl).andExpect(status().isOk()).andExpect(jsonPath("$.planning.soutenances", hasSize(1)));
        projet(rt, hawa, "Supervision réseau");
        projet(rt, idriss, "Annuaire LDAP");
        autoriser(rt, rtEt(fatime, kaltouma));
        String json = generer(rt).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[*].heureDebut", contains("08:00:00", "08:00:00")))
                .andExpect(jsonPath("$.planning.nonPlacees", hasSize(0)))
                .andReturn().getResponse().getContentAsString();
        // Une nouvelle requête ouvre une nouvelle transaction : le planning n'y est plus celui que la
        // génération vient d'écrire, comme en production (sinon la version n'avance pas).
        em.flush();
        em.clear();
        return ((Number) JsonPath.read(json, "$.planning.id")).longValue();
    }

    /** US-54 : refusé hors de l'année active, accepté dès qu'elle le redevient. */
    @Test
    void unChangementDeJuryEstReserveALAnneeActive() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long libre = libres(planning).getFirst();
        long version = version(planning);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);
        changer(responsable, planning, supervision, "PRESIDENT", libre, version).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.NON_ACTIVE)));
        AnneesArchivees.rendreActive(em, jdbc, annee, true);
        changer(responsable, planning, supervision, "PRESIDENT", libre, version).andExpect(status().isOk());
    }

    @Test
    void leJuryDUneAnneeArchiveeNeChangePlus() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long libre = libres(planning).getFirst();
        long version = version(planning);
        AnneesArchivees.archiver(em, jdbc, annee, admin);

        changer(responsable, planning, supervision, "PRESIDENT", libre, version).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.REFUS)));
    }

    @Test
    void lesChoixDonnentLesEchangesEtLaRaisonDesRefusSansNommerUneFiliereHorsPerimetre() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long annuaire = soutenance(planning, "Annuaire LDAP");
        long president = membre(supervision, RoleJury.PRESIDENT);
        long rapporteur = membre(supervision, RoleJury.RAPPORTEUR);
        List<Long> libres = libres(planning);
        String jure = "$.jures[?(@.utilisateurId == %d)].";

        mockMvc.perform(get(choix(planning, supervision, "PRESIDENT")).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").isNumber())
                .andExpect(jsonPath("$.role").value("PRESIDENT"))
                .andExpect(jsonPath("$.actuel").value(nom(president)))
                .andExpect(jsonPath("$.jures", hasSize(8)))
                .andExpect(jsonPath("$.jures[0].utilisateurId").value((int) president))
                .andExpect(jsonPath("$.jures[0].actuel").value(true))
                .andExpect(jsonPath("$.jures[0].jurys").value(1))
                .andExpect(jsonPath("$.jures[1].utilisateurId").value((int) rapporteur))
                .andExpect(jsonPath("$.jures[1].echange").value("RAPPORTEUR"))
                .andExpect(jsonPath("$.jures[1].possible").value(true))
                .andExpect(jsonPath("$.jures[1].raison").value(nullValue()))
                .andExpect(jsonPath(jure.formatted(libres.get(0)) + "possible", contains(true)))
                .andExpect(jsonPath(jure.formatted(libres.get(0)) + "jurys", contains(0)))
                .andExpect(jsonPath(jure.formatted(libres.get(1)) + "possible", contains(true)))
                .andExpect(jsonPath(jure.formatted(membre(annuaire, RoleJury.PRESIDENT)) + "raison",
                        contains(nom(membre(annuaire, RoleJury.PRESIDENT))
                                + " siège déjà à cette heure dans la soutenance « Annuaire LDAP ».")))
                .andExpect(jsonPath(jure.formatted(fatime.getId()) + "raison",
                        contains("Fatime Oumar n'est pas disponible à cette heure.")))
                .andExpect(jsonPath(jure.formatted(kaltouma.getId()) + "raison",
                        contains("Kaltouma Djibrine siège déjà dans une autre filière à cette heure.")))
                .andExpect(jsonPath("$.jures[2:4].possible", contains(true, true)))
                .andExpect(jsonPath("$.jures[4:].possible", contains(false, false, false, false)));

        // L'administrateur voit toutes les filières : GL est nommée.
        mockMvc.perform(get(choix(planning, supervision, "PRESIDENT")).with(role(admin)))
                .andExpect(jsonPath(jure.formatted(kaltouma.getId()) + "raison",
                        contains("Kaltouma Djibrine siège déjà en GL à cette heure.")));

        // L'encadrant ajouté à la liste reste à sa place : il siège d'office.
        autoriser(rt, rtEt(fatime, kaltouma, hawa));
        mockMvc.perform(get(choix(planning, supervision, "RAPPORTEUR")).with(role(responsable)))
                .andExpect(jsonPath(jure.formatted(hawa.getId()) + "possible", contains(false)))
                .andExpect(jsonPath(jure.formatted(hawa.getId()) + "raison", contains(
                        "Hawa Ahmat encadre ce projet et siège d'office comme encadrant : son rôle ne change pas.")));
    }

    @Test
    void leRemplacementChangeLeMembreLaisseUneTraceEtChangeLaVersion() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long president = membre(supervision, RoleJury.PRESIDENT);
        long libre = libres(planning).getFirst();
        long version = version(planning);

        changer(responsable, planning, supervision, "PRESIDENT", libre, version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.version").value(greaterThan((int) version)))
                .andExpect(jsonPath("$.planning.ajustements").value(1))
                .andExpect(jsonPath("$.planning.deplacements").value(0))
                .andExpect(jsonPath("$.planning.dernierAjustement.auteur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.planning.qualite.total").isNumber())
                .andExpect(jsonPath(sout("Supervision réseau") + ".juryModifie", contains(true)))
                .andExpect(jsonPath(sout("Supervision réseau") + ".deplacee", contains(false)))
                .andExpect(jsonPath(sout("Annuaire LDAP") + ".juryModifie", contains(false)))
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[?(@.role == 'PRESIDENT')].nom",
                        contains(nom(libre))));

        Map<String, Object> trace = jdbc.queryForMap("select * from ajustement_soutenance where planning_id = ?",
                planning);
        assertThat(trace.get("TYPE")).isEqualTo("REMPLACEMENT_JURE");
        assertThat(trace.get("ROLE")).isEqualTo("PRESIDENT");
        assertThat(trace.get("ROLE_ECHANGE")).isNull();
        assertThat(((Number) trace.get("ANCIEN_JURE_ID")).longValue()).isEqualTo(president);
        assertThat(((Number) trace.get("NOUVEAU_JURE_ID")).longValue()).isEqualTo(libre);
        assertThat(trace.get("ANCIEN_CRENEAU_ID")).isNull();
        assertThat(trace.get("NOUVELLE_SALLE_ID")).isNull();
        assertThat(jdbc.queryForObject("select count(*) from membre_jury where soutenance_id = ?", Integer.class,
                supervision)).isEqualTo(3);

        // Générer à nouveau avertit que l'ajustement sera perdu (H-23).
        mockMvc.perform(post("/api/plannings/generer").with(role(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + rt.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("L'ajustement fait à la main sera perdu.")));
    }

    @Test
    void laPersonneQuiEntreEstRefuseeAvecSaRaison() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long annuaire = soutenance(planning, "Annuaire LDAP");
        long version = version(planning);

        changer(responsable, planning, supervision, "PRESIDENT", fatime.getId(), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Fatime Oumar n'est pas disponible à cette heure."));
        long autre = membre(annuaire, RoleJury.RAPPORTEUR);
        changer(responsable, planning, supervision, "PRESIDENT", autre, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        nom(autre) + " siège déjà à cette heure dans la soutenance « Annuaire LDAP »."));
        changer(responsable, planning, supervision, "PRESIDENT", kaltouma.getId(), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Kaltouma Djibrine siège déjà dans une autre filière à cette heure."));
        changer(responsable, planning, supervision, "PRESIDENT", mariam.getId(), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Mariam Moussa n'est pas dans les jurés autorisés actifs de RT."));
        changer(responsable, planning, supervision, "PRESIDENT", hawa.getId(), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Hawa Ahmat encadre ce projet et siège d'office comme encadrant : son rôle ne change pas."));
        changer(responsable, planning, supervision, "PRESIDENT", 999_999L, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette personne n'existe plus : la page va se recharger."));
        // Un juré désactivé sort de la liste active.
        long libre = libres(planning).getFirst();
        em.flush();
        jdbc.update("update utilisateur set actif = false where id = ?", libre);
        em.clear();
        changer(responsable, planning, supervision, "PRESIDENT", libre, version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(nom(libre) + " n'est pas dans les jurés autorisés actifs de RT."));

        assertThat(version(planning)).isEqualTo(version);
        assertThat(jdbc.queryForObject("select count(*) from ajustement_soutenance", Integer.class)).isZero();
    }

    @Test
    void reposerLeMemeJureNeChangeRien() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);

        changer(responsable, planning, supervision, "PRESIDENT", membre(supervision, RoleJury.PRESIDENT), version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.version").value((int) version))
                .andExpect(jsonPath("$.planning.ajustements").value(0));
        assertThat(jdbc.queryForObject("select count(*) from ajustement_soutenance", Integer.class)).isZero();
    }

    /** Précision A : deux membres sortis de la liste se remplacent l'un après l'autre. */
    @Test
    void deuxMembresHorsListeSeRemplacentLUnApresLAutre() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long president = membre(supervision, RoleJury.PRESIDENT);
        long rapporteur = membre(supervision, RoleJury.RAPPORTEUR);
        List<Long> libres = libres(planning);
        juresRt.removeIf(u -> u.getId() == president || u.getId() == rapporteur);
        autoriser(rt, rtEt(fatime, kaltouma));

        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].planning.aRegenerer", contains(true)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].planning.horsListe", contains(2)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].planning.soutenances"
                        + "[?(@.projet.sujet == 'Supervision réseau')].jury[?(@.horsListe == true)].role",
                        contains("PRESIDENT", "RAPPORTEUR")));

        String json = changer(responsable, planning, supervision, "PRESIDENT", libres.get(0), version(planning))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.horsListe").value(1))
                .andReturn().getResponse().getContentAsString();
        long version = ((Number) JsonPath.read(json, "$.planning.version")).longValue();
        changer(responsable, planning, supervision, "RAPPORTEUR", libres.get(1), version)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.horsListe").value(0))
                .andExpect(jsonPath("$.planning.ajustements").value(2))
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[*].horsListe",
                        contains(false, false, false)));
    }

    /**
     * Précision D : un membre dont le compte est désactivé sort de la liste active et compte « hors
     * liste », même si la liste n'a pas changé ; l'encadrant interne, qui siège d'office, ne compte pas.
     */
    @Test
    void unCompteDesactiveCompteHorsListeMaisPasLEncadrant() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long president = membre(supervision, RoleJury.PRESIDENT);
        String rtPlanning = "$.filieres[?(@.code == 'RT')].planning.";

        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath(rtPlanning + "horsListe", contains(0)))
                .andExpect(jsonPath(rtPlanning + "aRegenerer", contains(false)));

        jdbc.update("update utilisateur set actif = false where id = ?", president);
        em.clear();
        mockMvc.perform(get("/api/plannings").with(role(responsable)))
                .andExpect(jsonPath(rtPlanning + "horsListe", contains(1)))
                .andExpect(jsonPath(rtPlanning + "aRegenerer", contains(false)))
                .andExpect(jsonPath(rtPlanning + "soutenances[?(@.projet.sujet == 'Supervision réseau')]"
                        + ".jury[?(@.horsListe == true)].role", contains("PRESIDENT")))
                .andExpect(jsonPath(rtPlanning + "soutenances[?(@.projet.sujet == 'Supervision réseau')]"
                        + ".jury[?(@.role == 'ENCADRANT')].horsListe", contains(false)));
    }

    @Test
    void lEchangeDeDeuxRolesGardeLesMemesPersonnesEtLeTrace() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long president = membre(supervision, RoleJury.PRESIDENT);
        long rapporteur = membre(supervision, RoleJury.RAPPORTEUR);

        changer(responsable, planning, supervision, "PRESIDENT", rapporteur, version(planning))
                .andExpect(status().isOk())
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[?(@.role == 'PRESIDENT')].nom",
                        contains(nom(rapporteur))))
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[?(@.role == 'RAPPORTEUR')].nom",
                        contains(nom(president))))
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[?(@.role == 'ENCADRANT')].nom",
                        contains("Hawa Ahmat")))
                .andExpect(jsonPath(sout("Supervision réseau") + ".juryModifie", contains(true)));

        Map<String, Object> trace = jdbc.queryForMap("select * from ajustement_soutenance where planning_id = ?",
                planning);
        assertThat(trace.get("TYPE")).isEqualTo("ECHANGE_ROLES");
        assertThat(trace.get("ROLE")).isEqualTo("PRESIDENT");
        assertThat(trace.get("ROLE_ECHANGE")).isEqualTo("RAPPORTEUR");
        assertThat(((Number) trace.get("ANCIEN_JURE_ID")).longValue()).isEqualTo(president);
        assertThat(((Number) trace.get("NOUVEAU_JURE_ID")).longValue()).isEqualTo(rapporteur);
        assertThat(jdbc.queryForObject("select count(*) from membre_jury where soutenance_id = ?", Integer.class,
                supervision)).isEqualTo(3);
    }

    /**
     * Précision B : un échange garde les mêmes personnes à la même heure. Il reste possible si l'un
     * des deux est sorti de la liste ou n'est plus disponible ; le choix le signale, et le problème
     * reste après l'échange.
     */
    @Test
    void unEchangeResteMemeSiUnMembreEstHorsListeOuIndisponible() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long president = membre(supervision, RoleJury.PRESIDENT);
        long rapporteur = membre(supervision, RoleJury.RAPPORTEUR);
        juresRt.removeIf(u -> u.getId() == rapporteur);
        autoriser(rt, rtEt(fatime, kaltouma));
        em.flush();
        jdbc.update("delete from disponibilite where utilisateur_id = ?", president);
        String jure = "$.jures[?(@.utilisateurId == %d)].";

        mockMvc.perform(get(choix(planning, supervision, "PRESIDENT")).with(role(responsable)))
                .andExpect(jsonPath(jure.formatted(rapporteur) + "echange", contains("RAPPORTEUR")))
                .andExpect(jsonPath(jure.formatted(rapporteur) + "possible", contains(true)))
                .andExpect(jsonPath(jure.formatted(rapporteur) + "raison", contains(nom(rapporteur)
                        + " n'est plus dans les jurés autorisés de RT. L'échange ne corrige pas ce point.")));
        mockMvc.perform(get(choix(planning, supervision, "RAPPORTEUR")).with(role(responsable)))
                .andExpect(jsonPath(jure.formatted(president) + "echange", contains("PRESIDENT")))
                .andExpect(jsonPath(jure.formatted(president) + "raison", contains(nom(president)
                        + " n'est pas disponible à cette heure. L'échange ne corrige pas ce point.")));

        changer(responsable, planning, supervision, "PRESIDENT", rapporteur, version(planning))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.horsListe").value(1))
                .andExpect(jsonPath(sout("Supervision réseau") + ".jury[?(@.role == 'PRESIDENT')].horsListe",
                        contains(true)));
    }

    @Test
    void lExaminateurDUnEncadrantExterneSeRemplaceEtLEncadrantJamais() throws Exception {
        periode(rt);
        juresRt.forEach(this::disponible);
        Utilisateur externe = utilisateurs.save(new Utilisateur("Adoum", "Khalil", "k.adoum@exemple-telecom.example",
                "x", Role.ENCADRANT_EXTERNE));
        projet(rt, externe, "Portail externe");
        autoriser(rt, rtEt());
        String json = generer(rt).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[0].jury[*].role",
                        containsInAnyOrder("PRESIDENT", "RAPPORTEUR", "EXAMINATEUR")))
                .andReturn().getResponse().getContentAsString();
        long planning = ((Number) JsonPath.read(json, "$.planning.id")).longValue();
        em.flush();
        em.clear();
        long portail = soutenance(planning, "Portail externe");
        long libre = libres(planning).getFirst();

        changer(responsable, planning, portail, "EXAMINATEUR", libre, version(planning))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[0].jury[?(@.role == 'EXAMINATEUR')].nom",
                        contains(nom(libre))));

        mockMvc.perform(get(choix(planning, portail, "ENCADRANT")).with(role(responsable)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "L'encadrant interne siège d'office dans le jury de son projet : il ne se remplace pas."));
        changer(responsable, planning, portail, "ENCADRANT", libre, version(planning))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(choix(planning, portail, "JURE")).with(role(responsable)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Rôle de jury inconnu : « JURE ». Rôles possibles : PRESIDENT, RAPPORTEUR, EXAMINATEUR."));
    }

    @Test
    void unJuryDEncadrantInterneNAPasDExaminateur() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");

        mockMvc.perform(get(choix(planning, supervision, "EXAMINATEUR")).with(role(responsable)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Ce jury n'a pas d'examinateur : l'encadrant du projet est de l'INSTA."));
    }

    @Test
    void versionDepasseePlanningPublieEtAccesSontRefuses() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long version = version(planning);
        List<Long> libres = libres(planning);
        changer(responsable, planning, supervision, "PRESIDENT", libres.get(0), version).andExpect(status().isOk());

        changer(admin, planning, supervision, "PRESIDENT", libres.get(1), version)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(
                        startsWith("Le planning de RT a changé depuis votre affichage (dernier ajustement par "
                                + "Brahim Oumar à "),
                        containsString(") : la page va se recharger."))));

        List<Number> ids = JsonPath.read(mockMvc.perform(get("/api/plannings").with(role(admin)))
                .andReturn().getResponse().getContentAsString(), "$.filieres[?(@.code == 'GL')].planning.id");
        long planningGl = ids.getFirst().longValue();
        long portail = soutenance(planningGl, "Portail client");
        mockMvc.perform(get(choix(planningGl, portail, "PRESIDENT")).with(role(responsable)))
                .andExpect(status().isNotFound());
        changer(responsable, planningGl, portail, "PRESIDENT", libres.get(1), 0).andExpect(status().isNotFound());
        mockMvc.perform(get(choix(planning, supervision, "PRESIDENT")).with(role(hawa)))
                .andExpect(status().isForbidden());
        changer(hawa, planning, supervision, "PRESIDENT", libres.get(1), 0).andExpect(status().isForbidden());

        em.flush();
        jdbc.update("update soutenance set statut = 'PLANIFIEE' where planning_id = ?", planning);
        em.clear();
        changer(responsable, planning, supervision, "PRESIDENT", libres.get(1), version(planning))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le planning de RT est publié : seul un brouillon s'ajuste."));
    }

    /** Pendant une génération, le changement est refusé avec le message du calcul en cours. */
    @Test
    void pendantUneGenerationLeChangementEstRefuse() throws Exception {
        long planning = scenario();
        long supervision = soutenance(planning, "Supervision réseau");
        long libre = libres(planning).getFirst();
        VerrouPlanning.Calcul calcul = new VerrouPlanning.Calcul(gl.getId(), "GL");
        assertThat(verrou.prendre(calcul)).isTrue();
        try {
            changer(responsable, planning, supervision, "PRESIDENT", libre, version(planning))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "Un autre calcul de planning est en cours : attendez qu'il se termine (moins de 30 s)."));
        } finally {
            verrou.rendre(calcul);
        }
    }

    // --- Outils ---

    private ResultActions changer(Utilisateur qui, long planning, long soutenance, String role, long utilisateur,
            long version) throws Exception {
        return mockMvc.perform(put("/api/plannings/" + planning + "/soutenances/" + soutenance + "/jury/" + role)
                .with(role(qui)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"utilisateurId\":" + utilisateur + ",\"version\":" + version + "}"));
    }

    private static String choix(long planning, long soutenance, String role) {
        return "/api/plannings/" + planning + "/soutenances/" + soutenance + "/jury/" + role + "/choix";
    }

    private static String sout(String sujet) {
        return "$.planning.soutenances[?(@.projet.sujet == '" + sujet + "')]";
    }

    /** Les jurés de RT, plus ceux donnés. */
    private Utilisateur[] rtEt(Utilisateur... autres) {
        return Stream.concat(juresRt.stream(), Stream.of(autres)).toArray(Utilisateur[]::new);
    }

    /** Les jurés disponibles de RT qui ne siègent dans aucun jury du planning. */
    private List<Long> libres(long planning) {
        em.flush();
        List<Long> occupes = jdbc.queryForList("select m.utilisateur_id from membre_jury m join soutenance s"
                + " on s.id = m.soutenance_id where s.planning_id = ?", Long.class, planning);
        return juresRt.stream().map(Utilisateur::getId).filter(id -> !occupes.contains(id)).sorted().toList();
    }

    private long membre(long soutenance, RoleJury role) {
        em.flush();
        return jdbc.queryForObject("select utilisateur_id from membre_jury where soutenance_id = ? and role = ?",
                Long.class, soutenance, role.name());
    }

    private String nom(long utilisateur) {
        return jdbc.queryForObject("select prenom || ' ' || nom from utilisateur where id = ?", String.class,
                utilisateur);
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

    private Utilisateur enseignant(String nom, String prenom) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", Role.ENSEIGNANT));
    }

    private void periode(Filiere f) {
        periodes.definir(admin.getId(), f.getId(), new DemandePeriode(lundi, lundi, LocalTime.parse("08:00"),
                LocalTime.parse("08:45"), 45, SEMAINE, null, null, false));
    }

    private void disponible(Utilisateur u) {
        disponibilites.save(new Disponibilite(u, annee, new Plage(lundi, LocalTime.parse("08:00"),
                LocalTime.parse("12:00"))));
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
