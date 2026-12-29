package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.web.server.ResponseStatusException;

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
 * US-45 : le responsable de filière publie le planning des soutenances (H-26). Le serveur reprend
 * chaque contrôle avec les données du moment : une contrainte dure violée empêche de publier, avec sa
 * raison et ce que l'utilisateur peut faire ; les soutenances non placées doivent être confirmées ;
 * le planning publié ne se modifie plus.
 *
 * <p>Le scénario, un lundi, sur trois créneaux (8 h 00, 8 h 45, 9 h 30) et trois salles : GL est
 * généré d'abord, et « Portail client » de Youssouf y occupe la salle A à 8 h 00, avec Kaltouma et
 * Mariam. En RT, « Annuaire LDAP » d'Idriss est placé à 8 h 00 en salle B, avec deux jurés de RT ;
 * « Supervision réseau » de Hawa n'est pas placé, faute de disponibilités de son encadrante.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PublicationPlanningControllerTest {

    private static final Set<DayOfWeek> SEMAINE = Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
    private static final String REGENERER = "Générez à nouveau le planning (bouton « Générer à nouveau ») : "
            + "cela efface les ajustements faits à la main.";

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
    private Utilisateur youssouf;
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
        youssouf = enseignant("Hassan", "Youssouf");
        kaltouma = enseignant("Djibrine", "Kaltouma");
        mariam = enseignant("Moussa", "Mariam");
        juresRt = List.of(enseignant("Mahamat", "Ali"), enseignant("Djibrine", "Yaya"),
                enseignant("Adoum", "Achta"), enseignant("Issa", "Zara"));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        for (String nom : List.of("Salle A", "Salle B", "Salle C")) {
            salles.save(new Salle(nom, 30, null));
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
        Stream.concat(Stream.of(idriss, kaltouma, mariam, youssouf), juresRt.stream())
                .forEach(u -> disponible(u, "08:00", "12:00"));
        projet(gl, youssouf, "Portail client");
        autoriser(gl, kaltouma, mariam);
        generer(gl, false).andExpect(status().isOk());
        projet(rt, idriss, "Annuaire LDAP");
        projet(rt, hawa, "Supervision réseau");
        autoriser(rt, juresRt.toArray(Utilisateur[]::new));
        String json = generer(rt, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[*].projet.sujet", contains("Annuaire LDAP")))
                .andExpect(jsonPath("$.planning.soutenances[0].salle").value("Salle B"))
                .andExpect(jsonPath("$.planning.nonPlacees", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        // Une nouvelle requête ouvre une nouvelle transaction, comme en production.
        em.flush();
        em.clear();
        return ((Number) JsonPath.read(json, "$.planning.id")).longValue();
    }

    /** US-54 : refusé hors de l'année active, accepté dès qu'elle le redevient. */
    @Test
    void laPublicationEstReserveeALAnneeActive() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);
        publier(responsable, planning, version, supervision).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.NON_ACTIVE)));
        AnneesArchivees.rendreActive(em, jdbc, annee, true);
        publier(responsable, planning, version, supervision).andExpect(status().isOk());
    }

    @Test
    void lePlanningDUneAnneeArchiveeNeSePubliePlus() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        AnneesArchivees.archiver(em, jdbc, annee, admin);

        publier(responsable, planning, version, supervision).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString(AnneesArchivees.REFUS)));
    }

    @Test
    void laVerificationDonneChaqueBlocageAvecSonRemedeEtLaPublicationLesRefuse() throws Exception {
        long planning = scenario();
        Utilisateur president = membre("Annuaire LDAP", RoleJury.PRESIDENT);
        jdbc.update("delete from disponibilite where utilisateur_id = ?", president.getId());
        jdbc.update("update salle set actif = false where nom = 'Salle B'");
        String quiPresident = president.getPrenom() + " " + president.getNom() + " (président)";

        controles(responsable, planning).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(version(planning)))
                .andExpect(jsonPath("$.soutenances").value(1))
                .andExpect(jsonPath("$.blocages", hasSize(2)))
                .andExpect(jsonPath("$.blocages[0].projet").value("Annuaire LDAP"))
                .andExpect(jsonPath("$.blocages[0].salle").value("Salle B"))
                .andExpect(jsonPath("$.blocages[0].heureDebut").value("08:00:00"))
                .andExpect(jsonPath("$.blocages[0].soutenanceId").isNumber())
                .andExpect(jsonPath("$.blocages[0].raison").value("Salle B a été désactivée."))
                .andExpect(jsonPath("$.blocages[0].remede").value("Déplacez la soutenance (bouton « Déplacer »), ou "
                        + "demandez à l'administrateur de réactiver la salle."))
                .andExpect(jsonPath("$.blocages[1].raison").value(quiPresident
                        + " n'est pas disponible à cette heure."))
                .andExpect(jsonPath("$.blocages[1].remede").value("Déplacez la soutenance ou remplacez ce membre "
                        + "(boutons « Déplacer » et « Remplacer »)."))
                .andExpect(jsonPath("$.nonPlacees[*].sujet", contains("Supervision réseau")))
                .andExpect(jsonPath("$.nonPlacees[0].abandonne").value(false))
                .andExpect(jsonPath("$.avertissements", contains("Les constats des soutenances non placées datent "
                        + "de la génération : « Placer à la main » cherche une place avec les données d'aujourd'hui.")));

        controles(admin, planning).andExpect(jsonPath("$.blocages[0].remede").value(
                "Déplacez la soutenance (bouton « Déplacer »), ou réactivez la salle sur la page « Salles »."));

        publier(responsable, planning, version(planning), projet("Supervision réseau"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Publication refusée : 2 problèmes restent à corriger. "
                        + "Le premier : « Annuaire LDAP » : Salle B a été désactivée."));
        assertThat(publieLe(planning)).isNull();
    }

    @Test
    void unJureHorsListeOuDesactiveUnEncadrantChangeEtUnProjetAbandonneBloquent() throws Exception {
        long planning = scenario();
        Utilisateur president = membre("Annuaire LDAP", RoleJury.PRESIDENT);
        Utilisateur rapporteur = membre("Annuaire LDAP", RoleJury.RAPPORTEUR);
        autoriser(rt, juresRt.stream().filter(u -> !u.getId().equals(rapporteur.getId()))
                .toArray(Utilisateur[]::new));
        jdbc.update("update utilisateur set actif = false where id = ?", president.getId());
        em.clear();

        controles(responsable, planning)
                .andExpect(jsonPath("$.blocages[*].raison", contains(
                        president.getPrenom() + " " + president.getNom() + " (président) : son compte est désactivé.",
                        rapporteur.getPrenom() + " " + rapporteur.getNom()
                                + " (rapporteur) n'est plus dans les jurés autorisés de RT.")))
                .andExpect(jsonPath("$.blocages[*].remede", contains("Remplacez ce membre (bouton « Remplacer »).",
                        "Remplacez ce membre (bouton « Remplacer »).")))
                .andExpect(jsonPath("$.avertissements", hasSize(1)));

        // L'encadrant de « Portail client » change : son jury de GL n'est plus juste (C-01).
        Utilisateur nadia = enseignant("Brahim", "Nadia");
        Projet portail = projets.findById(projet("Portail client")).orElseThrow();
        Sujet s = new Sujet(nadia, annee, new Sujet.Contenu("Portail client", "Une description", "Des objectifs",
                null, "Réseaux", 2, List.of(gl), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        portail.changerSujet(sujets.save(s));
        em.flush();
        em.clear();
        controles(admin, planningDe(gl)).andExpect(jsonPath("$.blocages", hasSize(1)))
                .andExpect(jsonPath("$.blocages[0].raison").value("L'encadrant du projet a changé depuis la "
                        + "génération : c'est maintenant Nadia Brahim, et non plus Youssouf Hassan."))
                .andExpect(jsonPath("$.blocages[0].remede").value(REGENERER));

        // Un projet abandonné n'a plus de soutenance à tenir : rien d'autre n'est signalé pour lui.
        jdbc.update("update projet set etat = 'ABANDONNE' where id = ?", projet("Annuaire LDAP"));
        em.clear();
        controles(responsable, planning).andExpect(jsonPath("$.blocages", hasSize(1)))
                .andExpect(jsonPath("$.blocages[0].raison").value("Le projet a été abandonné depuis la génération."))
                .andExpect(jsonPath("$.blocages[0].remede").value(REGENERER));
    }

    @Test
    void lEncadrantSiegeDOfficeEtLeFiletDuVerificateurVoitLeReste() throws Exception {
        long planning = scenario();
        jdbc.update("delete from disponibilite where utilisateur_id = ?", idriss.getId());
        controles(responsable, planning).andExpect(jsonPath("$.blocages", hasSize(1)))
                .andExpect(jsonPath("$.blocages[0].raison").value("Idriss Saleh (encadrant) n'est pas disponible à "
                        + "cette heure."))
                .andExpect(jsonPath("$.blocages[0].remede").value("Déplacez la soutenance (bouton « Déplacer ») : "
                        + "l'encadrant siège d'office."));

        jdbc.update("update utilisateur set actif = false where id = ?", idriss.getId());
        em.clear();
        controles(responsable, planning)
                .andExpect(jsonPath("$.blocages[0].raison").value("Idriss Saleh (encadrant) : son compte est désactivé."))
                .andExpect(jsonPath("$.blocages[0].remede").value("Demandez à l'administrateur de réactiver son compte."));
        controles(admin, planning)
                .andExpect(jsonPath("$.blocages[0].remede").value("Réactivez son compte sur la page « Comptes »."));
        publier(responsable, planning, version(planning), projet("Supervision réseau"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Publication refusée : un problème reste à corriger. "
                        + "« Annuaire LDAP » : Idriss Saleh (encadrant) : son compte est désactivé."));

        // Un jury incomplet, écrit à la main en base : aucun contrôle lisible ne le voit, le vérificateur si.
        jdbc.update("update utilisateur set actif = true where id = ?", idriss.getId());
        disponible(idriss, "08:00", "12:00");
        jdbc.update("delete from membre_jury where role = 'RAPPORTEUR' and soutenance_id in "
                + "(select id from soutenance where planning_id = ?)", planning);
        em.flush();
        em.clear();
        controles(responsable, planning).andExpect(jsonPath("$.blocages", hasSize(1)))
                .andExpect(jsonPath("$.blocages[0].projet", nullValue()))
                .andExpect(jsonPath("$.blocages[0].raison").value("Contrainte dure non respectée : C-02 : le jury ne "
                        + "compte pas 3 membres distincts (projet " + projet("Annuaire LDAP") + ")."))
                .andExpect(jsonPath("$.blocages[0].remede").value(REGENERER));

        // L'encadrant de « Portail client » devient externe : un examinateur de l'INSTA devrait siéger.
        Utilisateur nour = utilisateurs.save(new Utilisateur("Hissein", "Nour", "n.hissein@entreprise.example", "x",
                Role.ENCADRANT_EXTERNE));
        Projet portail = projets.findById(projet("Portail client")).orElseThrow();
        Sujet s = new Sujet(nour, annee, new Sujet.Contenu("Portail client", "Une description", "Des objectifs",
                null, "Réseaux", 2, List.of(gl), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        portail.changerSujet(sujets.save(s));
        em.flush();
        em.clear();
        controles(admin, planningDe(gl)).andExpect(jsonPath("$.blocages[0].raison").value("L'encadrant du projet a "
                + "changé depuis la génération : c'est maintenant Nour Hissein, encadrant externe, qu'un examinateur "
                + "de l'INSTA doit remplacer dans le jury."));
    }

    @Test
    void uneAutreFiliereNEstNommeeQueDansLePerimetreEtUnProjetNouveauBloque() throws Exception {
        long planning = scenario();
        // Modifiée à la main en base : GL prend la salle B à 8 h 00, déjà occupée par RT.
        jdbc.update("update soutenance set salle_id = (select id from salle where nom = 'Salle B') "
                + "where planning_id = ?", planningDe(gl));
        projet(rt, juresRt.getFirst(), "Capteurs");
        em.flush();
        em.clear();

        controles(responsable, planning)
                .andExpect(jsonPath("$.blocages[*].raison", contains("Salle B est prise par une autre filière à cette "
                        + "heure.", "Ce projet a été attribué après la génération : il n'est pas dans le planning.")))
                .andExpect(jsonPath("$.blocages[0].remede").value(
                        "Déplacez l'une des deux soutenances (bouton « Déplacer »)."))
                .andExpect(jsonPath("$.blocages[1].projet").value("Capteurs"))
                .andExpect(jsonPath("$.blocages[1].soutenanceId", nullValue()))
                .andExpect(jsonPath("$.blocages[1].date", nullValue()))
                .andExpect(jsonPath("$.blocages[1].remede").value(REGENERER));
        controles(admin, planning).andExpect(jsonPath("$.blocages[0].raison")
                .value("Salle B est prise par GL à cette heure."));
    }

    @Test
    void lesNonPlaceesDoiventEtreConfirmeesAuServeurPuisLePlanningEstPublie() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        long version = version(planning);
        // La liste change sans qu'aucun membre n'en sorte : un avertissement, pas un blocage.
        autoriser(rt, Stream.concat(juresRt.stream(), Stream.of(kaltouma)).toArray(Utilisateur[]::new));
        controles(responsable, planning).andExpect(jsonPath("$.blocages", hasSize(0)))
                .andExpect(jsonPath("$.avertissements[0]").value("La liste des jurés autorisés de RT a changé depuis "
                        + "la génération, mais aucun membre d'un jury n'en est sorti."));

        publier(responsable, planning, version).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Une soutenance n'est pas placée : « Supervision réseau ». "
                        + "Confirmez pour publier sans elle : elle restera non planifiée."));
        publier(responsable, planning, version, supervision).andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.publication.auteur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.planning.publication.date").isString())
                .andExpect(jsonPath("$.planning.soutenances[0].statut").value("PLANIFIEE"))
                .andExpect(jsonPath("$.planning.nonPlacees[*].projet.sujet", contains("Supervision réseau")))
                .andExpect(jsonPath("$.planning.version").value(greaterThan((int) version)));
        em.flush();
        assertThat(publieLe(planning)).isNotNull();
        assertThat(jdbc.queryForObject("select publie_par_id from planning where id = ?", Long.class, planning))
                .isEqualTo(responsable.getId());

        String deja = "Le planning de RT a déjà été publié par Brahim Oumar le ";
        publier(admin, planning, version(planning), supervision).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(allOf(startsWith(deja), endsWith(" : la page va se recharger."))));
        controles(responsable, planning).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(startsWith(deja)));
    }

    @Test
    void unPlanningSansSoutenancePlaceeNeSePubliePas() throws Exception {
        periode(rt);
        projet(rt, hawa, "Supervision réseau");
        juresRt.forEach(u -> disponible(u, "08:00", "12:00"));
        autoriser(rt, juresRt.toArray(Utilisateur[]::new));
        generer(rt, false).andExpect(status().isOk()).andExpect(jsonPath("$.planning.soutenances", hasSize(0)));
        long planning = planningDe(rt);

        publier(responsable, planning, version(planning), projet("Supervision réseau"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Le planning de RT ne compte aucune soutenance placée : il n'y a rien à publier."));
    }

    @Test
    void lePlanningPublieNeSeModifiePlus() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        Utilisateur president = membre("Annuaire LDAP", RoleJury.PRESIDENT);
        publier(responsable, planning, version(planning), supervision).andExpect(status().isOk());
        em.flush();
        em.clear();
        long version = version(planning);

        generer(rt, true).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Le planning de RT est publié : il ne se génère plus à nouveau. Pour corriger un imprévu, "
                        + "retirez d'abord sa publication."));
        assertThatThrownBy(() -> periode(rt)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Le planning de RT est publié : la période de ses soutenances ne se modifie plus.");
        String brouillon = "Le planning de RT est publié : seul un brouillon s'ajuste.";
        Long ldap = jdbc.queryForObject("select id from soutenance where planning_id = ?", Long.class, planning);
        Long creneau930 = jdbc.queryForObject("select c.id from creneau c join periode_soutenance p on p.id = "
                + "c.periode_id where p.filiere_id = ? and c.heure_debut = '09:30:00'", Long.class, rt.getId());
        mockMvc.perform(put("/api/plannings/" + planning + "/soutenances/" + ldap + "/place").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content("{\"creneauId\":" + creneau930 + ",\"salleId\":"
                        + salle("Salle C") + ",\"version\":" + version + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(brouillon));
        mockMvc.perform(post("/api/plannings/" + planning + "/non-placees/" + supervision + "/placement")
                .with(role(responsable)).contentType(MediaType.APPLICATION_JSON).content("{\"creneauId\":"
                        + creneau930 + ",\"salleId\":" + salle("Salle C") + ",\"jury\":{},\"version\":" + version + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(brouillon));

        mockMvc.perform(patch("/api/admin/salles/" + salle("Salle B") + "/activation").with(role(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"actif\":false}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                        "La salle « Salle B » accueille une soutenance publiée (RT) : elle ne peut pas être désactivée."));
        mockMvc.perform(patch("/api/admin/salles/" + salle("Salle C") + "/activation").with(role(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"actif\":false}")).andExpect(status().isOk());

        // Le président ne peut pas retirer 8 h 00 - 9 h 00, mais il change ses autres cases dans la même saisie.
        disponibilites(president, "09:00").andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(allOf(
                startsWith("Vous siégez au jury de la soutenance « Annuaire LDAP », le "),
                containsString(" à 8 h 00 (Salle B), et son planning est publié : gardez cette disponibilité cochée, "
                        + "ou contactez le responsable de la filière RT. Vos autres cases restent modifiables."))));
        disponibilites(president, "08:00", "08:30").andExpect(status().isOk());
        disponibilites(hawa).andExpect(status().isOk());
    }

    /**
     * US-79 : après le retrait de la publication, chaque refus de {@link #lePlanningPublieNeSeModifiePlus}
     * se lève, un par un. Les soutenances sont placées dans le futur, pour que le retrait soit permis
     * avec l'horloge réelle.
     */
    @Test
    void apresLeRetraitDeLaPublicationLePlanningSeCorrigeANouveau() throws Exception {
        lundi = Fuseau.aujourdhui().plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        long planning = scenario();
        long supervision = projet("Supervision réseau");
        Utilisateur president = membre("Annuaire LDAP", RoleJury.PRESIDENT);
        publier(responsable, planning, version(planning), supervision).andExpect(status().isOk());
        em.flush();
        em.clear();
        mockMvc.perform(post("/api/plannings/" + planning + "/retrait").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version(planning) + ",\"motif\":\"Président du jury malade\"}"))
                .andExpect(status().isOk());
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject("select count(*) from soutenance where statut = 'PLANIFIEE'", Long.class))
                .as("le sujet d'un groupe n'est plus figé par une soutenance publiée (US-45)").isZero();

        // La salle, puis les disponibilités du président : plus aucune soutenance publiée ne les retient.
        mockMvc.perform(patch("/api/admin/salles/" + salle("Salle B") + "/activation").with(role(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"actif\":false}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/admin/salles/" + salle("Salle B") + "/activation").with(role(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"actif\":true}")).andExpect(status().isOk());
        disponibilites(president, "09:00", "09:30", "10:00").andExpect(status().isOk());

        // Les ajustements à la main : le planning est de nouveau un brouillon.
        Long ldap = jdbc.queryForObject("select id from soutenance where planning_id = ?", Long.class, planning);
        Long creneau930 = jdbc.queryForObject("select c.id from creneau c join periode_soutenance p on p.id = "
                + "c.periode_id where p.filiere_id = ? and c.heure_debut = '09:30:00'", Long.class, rt.getId());
        mockMvc.perform(put("/api/plannings/" + planning + "/soutenances/" + ldap + "/place").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content("{\"creneauId\":" + creneau930 + ",\"salleId\":"
                        + salle("Salle C") + ",\"version\":" + version(planning) + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning.soutenances[0].salle").value("Salle C"));
        mockMvc.perform(post("/api/plannings/" + planning + "/non-placees/" + supervision + "/placement")
                .with(role(responsable)).contentType(MediaType.APPLICATION_JSON).content("{\"creneauId\":"
                        + creneau930 + ",\"salleId\":" + salle("Salle C") + ",\"jury\":{},\"version\":"
                        + version(planning) + "}"))
                // Le contrôle du brouillon passe ; c'est maintenant le jury, laissé vide ici, qui est vérifié.
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Jury incomplet : il manque le président."));
        em.clear();

        // La période, puis une nouvelle génération et une nouvelle publication.
        periode(rt);
        generer(rt, true).andExpect(status().isOk());
        em.flush();
        em.clear();
        long nouveau = planningDe(rt);
        publier(responsable, nouveau, version(nouveau), projet("Supervision réseau")).andExpect(status().isOk());
        assertThat(publieLe(nouveau)).isNotNull();
    }

    @Test
    void versionDepasseeAccesEtCalculEnCoursSontRefuses() throws Exception {
        long planning = scenario();
        long supervision = projet("Supervision réseau");

        publier(responsable, planning, version(planning) - 1, supervision).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(startsWith("Le planning de RT a changé depuis votre affichage")));
        controles(hawa, planning).andExpect(status().isForbidden());
        publier(hawa, planning, version(planning), supervision).andExpect(status().isForbidden());
        controles(responsable, planningDe(gl)).andExpect(status().isNotFound());

        VerrouPlanning.Calcul calcul = new VerrouPlanning.Calcul(gl.getId(), "GL");
        assertThat(verrou.prendre(calcul)).isTrue();
        try {
            publier(responsable, planning, version(planning), supervision).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(
                            "Un autre calcul de planning est en cours : attendez qu'il se termine (moins de 30 s)."));
        } finally {
            verrou.rendre(calcul);
        }
        assertThat(publieLe(planning)).isNull();
    }

    // --- Outils ---

    private ResultActions controles(Utilisateur qui, long planning) throws Exception {
        return mockMvc.perform(get("/api/plannings/" + planning + "/publication").with(role(qui)));
    }

    private ResultActions publier(Utilisateur qui, long planning, long version, Long... confirmees) throws Exception {
        String ids = Stream.of(confirmees).map(String::valueOf).collect(Collectors.joining(","));
        return mockMvc.perform(post("/api/plannings/" + planning + "/publication").with(role(qui))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version + ",\"nonPlaceesConfirmees\":[" + ids + "]}"));
    }

    private ResultActions disponibilites(Utilisateur qui, String... debuts) throws Exception {
        String cases = Stream.of(debuts).map(d -> "{\"date\":\"" + lundi + "\",\"debut\":\"" + d + "\"}")
                .collect(Collectors.joining(","));
        return mockMvc.perform(put("/api/soutenances/disponibilites").with(role(qui))
                .contentType(MediaType.APPLICATION_JSON).content("{\"cases\":[" + cases + "]}"));
    }

    private Utilisateur membre(String sujet, RoleJury role) {
        em.flush();
        Long id = jdbc.queryForObject("select m.utilisateur_id from membre_jury m join soutenance so on so.id = "
                + "m.soutenance_id join projet p on p.id = so.projet_id join sujet s on s.id = p.sujet_id "
                + "where s.titre = ? and m.role = ?", Long.class, sujet, role.name());
        return utilisateurs.findById(id).orElseThrow();
    }

    private java.time.OffsetDateTime publieLe(long planning) {
        em.flush();
        return jdbc.queryForObject("select publie_le from planning where id = ?", java.time.OffsetDateTime.class,
                planning);
    }

    private long planningDe(Filiere f) {
        em.flush();
        return jdbc.queryForObject("select id from planning where filiere_id = ?", Long.class, f.getId());
    }

    private long salle(String nom) {
        return jdbc.queryForObject("select id from salle where nom = ?", Long.class, nom);
    }

    private long projet(String sujet) {
        em.flush();
        return jdbc.queryForObject("select p.id from projet p join sujet s on s.id = p.sujet_id where s.titre = ?"
                + " order by p.id limit 1", Long.class, sujet);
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
                LocalTime.parse("10:15"), 45, SEMAINE, null, null, true));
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

    private ResultActions generer(Filiere f, boolean remplacer) throws Exception {
        return mockMvc.perform(post("/api/plannings/generer").with(role(f == rt ? responsable : admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + f.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":" + remplacer + "}"));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
