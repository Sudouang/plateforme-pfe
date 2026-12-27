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
 * Mesure de l'US-77, faite en local et non dans la CI : sur un planning de 100 soutenances placées
 * par le glouton (H2, comme les autres tests), temps de calcul des places puis du jury proposé pour
 * la 101e, non placée. Une seule exécution, chiffres écrits dans la sortie du test.
 *
 * <pre>./mvnw test -Dtest=MesurePlacementTest -Dmesures=true</pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "mesures", matches = "true")
class MesurePlacementTest {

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
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private int etudiants;

    @Test
    @SuppressWarnings("unchecked")
    void mesurerLesPlacesEtLeJurySurCentSoutenances() throws Exception {
        Utilisateur responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        Utilisateur admin = utilisateurs.save(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        Filiere rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi,
                responsable));
        for (String nom : List.of("Salle A", "Salle B", "Salle C", "Salle D")) {
            salles.save(new Salle(nom, 30, null));
        }
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow();
        LocalDate lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        periodes.definir(admin.getId(), rt.getId(), new DemandePeriode(lundi, lundi.plusDays(3),
                LocalTime.parse("08:00"), LocalTime.parse("15:30"), 45, SEMAINE, null, null, false));

        List<Utilisateur> enseignants = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            Utilisateur u = utilisateurs.save(new Utilisateur("Nom" + i, "Enseignant" + i,
                    "enseignant" + i + "@insta.example", "x", Role.ENSEIGNANT));
            enseignants.add(u);
            for (int j = 0; j < 4; j++) {
                disponibilites.save(new Disponibilite(u, annee, new Plage(lundi.plusDays(j), LocalTime.parse("08:00"),
                        LocalTime.parse("15:30"))));
            }
        }
        for (int i = 0; i < 100; i++) {
            projet(annee, rt, responsable, enseignants.get(i % 25), "Projet " + (i + 1));
        }
        Utilisateur tardif = utilisateurs.save(new Utilisateur("Tardif", "Encadrant", "tardif@insta.example", "x",
                Role.ENSEIGNANT));
        projet(annee, rt, responsable, tardif, "Projet 101");
        listes.save(new ListeJures(rt, annee, Set.copyOf(enseignants), admin));
        em.flush();

        String json = mockMvc.perform(post("/api/plannings/generer").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"filiereId\":" + rt.getId() + ",\"algorithme\":\"GLOUTON\",\"remplacer\":false}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat((List<?>) JsonPath.read(json, "$.planning.soutenances")).hasSize(100);
        long planning = ((Number) JsonPath.read(json, "$.planning.id")).longValue();
        for (int j = 0; j < 4; j++) {
            disponibilites.save(new Disponibilite(tardif, annee, new Plage(lundi.plusDays(j), LocalTime.parse("08:00"),
                    LocalTime.parse("15:30"))));
        }
        long projet = jdbc.queryForObject("select p.id from projet p join sujet s on s.id = p.sujet_id"
                + " where s.titre = 'Projet 101'", Long.class);
        em.flush();
        em.clear();

        long t0 = System.nanoTime();
        String places = mockMvc.perform(get("/api/plannings/" + planning + "/non-placees/" + projet + "/places")
                .with(role(responsable))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long t1 = System.nanoTime();
        long creneauId = 0;
        long salleId = 0;
        List<Map<String, Object>> liste = JsonPath.read(places, "$.creneaux");
        for (Map<String, Object> c : liste) {
            List<Map<String, Object>> sallesDuCreneau = (List<Map<String, Object>>) c.get("salles");
            var libre = sallesDuCreneau.stream().filter(x -> Boolean.TRUE.equals(x.get("possible"))).findFirst();
            if (libre.isPresent()) {
                creneauId = ((Number) c.get("creneauId")).longValue();
                salleId = ((Number) libre.get().get("salleId")).longValue();
                break;
            }
        }
        em.clear();
        long t2 = System.nanoTime();
        mockMvc.perform(get("/api/plannings/" + planning + "/non-placees/" + projet + "/jury?creneauId="
                + creneauId + "&salleId=" + salleId).with(role(responsable)))
                .andExpect(status().isOk());
        long t3 = System.nanoTime();
        int cases = ((List<?>) JsonPath.read(places, "$.creneaux[*].salles[*]")).size();
        System.out.println("MESURE US-77 : places " + (t1 - t0) / 1_000_000 + " ms (" + cases
                + " cases), jury proposé " + (t3 - t2) / 1_000_000 + " ms");
    }

    private void projet(AnneeUniversitaire annee, Filiere f, Utilisateur responsable, Utilisateur encadrant,
            String titre) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(f), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        etudiants += 2;
        projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, f,
                utilisateurs.save(new Utilisateur("Etudiant" + etudiants, "Fictif", "etudiant" + etudiants
                        + "@insta.example", "x", Role.ETUDIANT)),
                utilisateurs.save(new Utilisateur("Etudiant" + (etudiants - 1), "Fictif", "etudiant"
                        + (etudiants - 1) + "@insta.example", "x", Role.ETUDIANT)))), sujets.save(s)));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
