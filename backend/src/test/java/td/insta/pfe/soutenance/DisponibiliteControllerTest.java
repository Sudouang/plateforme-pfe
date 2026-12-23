package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.soutenance.PeriodeDtos.DemandePeriode;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-40 : chacun saisit ses disponibilités sur une grille de 30 minutes, une seule fois pour toutes
 * les filières ; elles restent modifiables et survivent à un changement de période.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DisponibiliteControllerTest {

    private static final String URL = "/api/soutenances/disponibilites";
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
    private CreneauRepository creneaux;

    @Autowired
    private DisponibiliteRepository disponibilites;

    private Utilisateur responsable;
    private Utilisateur enseignant;
    private Utilisateur externe;
    private Filiere gl;
    private Filiere rt;
    private AnneeUniversitaire annee;
    /** Un lundi de l'année, déjà passé : les dates passées restent acceptées. */
    private LocalDate lundi;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        enseignant = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x",
                Role.ENSEIGNANT));
        externe = utilisateurs.save(new Utilisateur("Abakar", "Moussa", "m.abakar@insta.example", "x",
                Role.ENCADRANT_EXTERNE));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, responsable));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    @Test
    void sansPeriodeLaGrilleEstVide() throws Exception {
        mockMvc.perform(get(URL).with(role(enseignant)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                .andExpect(jsonPath("$.facultatif").value(false))
                .andExpect(jsonPath("$.pasMinutes").value(30))
                .andExpect(jsonPath("$.jours", hasSize(0)))
                .andExpect(jsonPath("$.plagesIgnorees").value(0));
    }

    @Test
    void laGrilleReunitLesJoursEtLesHeuresDeToutesLesFilieres() throws Exception {
        definir(rt, lundi, lundi.plusDays(4), 45, "08:00", "17:00", "12:00", "13:00", false);
        definir(gl, lundi.plusDays(7), lundi.plusDays(7), 60, "14:00", "16:00", null, null, false);

        mockMvc.perform(get(URL).with(role(enseignant)))
                .andExpect(jsonPath("$.jours", hasSize(6)))
                .andExpect(jsonPath("$.jours[0].date").value(lundi.toString()))
                .andExpect(jsonPath("$.jours[0].cases", hasSize(16)))
                .andExpect(jsonPath("$.jours[0].cases[0]").value("08:00:00"))
                .andExpect(jsonPath("$.jours[0].cases[8]").value("13:00:00"))
                .andExpect(jsonPath("$.jours[0].cochees", hasSize(0)))
                .andExpect(jsonPath("$.jours[5].date").value(lundi.plusDays(7).toString()))
                .andExpect(jsonPath("$.jours[5].cases", contains("14:00:00", "14:30:00", "15:00:00", "15:30:00")));
    }

    @Test
    void uneSeuleSaisieCouvreLesCreneauxDeDeuxFilieresDeDureesDifferentes() throws Exception {
        definir(rt, lundi, lundi, 45, "08:00", "12:00", null, null, false);
        definir(gl, lundi, lundi, 60, "08:00", "12:00", null, null, false);

        enregistrer(enseignant, cases(lundi, "08:00", "08:30", "09:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jours[0].cochees", contains("08:00:00", "08:30:00", "09:00:00")));

        List<Disponibilite> plages = disponibilites
                .findByUtilisateurIdAndAnneeIdOrderByDateAscHeureDebutAsc(enseignant.getId(), annee.getId());
        assertThat(plages).extracting(Disponibilite::plage)
                .containsExactly(new Plage(lundi, LocalTime.of(8, 0), LocalTime.of(9, 30)));
        Disponibilite plage = plages.getFirst();
        // RT : 08:00-08:45 et 08:45-09:30 couverts ; GL : 08:00-09:00 couvert, 09:00-10:00 non.
        assertThat(creneaux.findByPeriodeAnneeIdOrderByDateAscHeureDebutAsc(annee.getId()).stream()
                .filter(plage::couvre)
                .map(c -> c.getPeriode().getFiliere().getCode() + " " + c.getHeureDebut() + "-" + c.getHeureFin())
                .collect(Collectors.toSet()))
                .containsExactlyInAnyOrder("RT 08:00-08:45", "RT 08:45-09:30", "GL 08:00-09:00");
    }

    @Test
    void chacunNeVoitQueSesPropresDisponibilites() throws Exception {
        definir(rt, lundi, lundi, 45, "08:00", "12:00", null, null, false);
        enregistrer(enseignant, cases(lundi, "08:00")).andExpect(status().isOk());

        mockMvc.perform(get(URL).with(role(responsable)))
                .andExpect(jsonPath("$.jours[0].cochees", hasSize(0)));
        mockMvc.perform(get(URL).with(role(enseignant)))
                .andExpect(jsonPath("$.jours[0].cochees", contains("08:00:00")));
    }

    @Test
    void enregistrerRemplaceLaSaisiePrecedente() throws Exception {
        definir(rt, lundi, lundi.plusDays(1), 45, "08:00", "12:00", null, null, false);
        enregistrer(enseignant, cases(lundi, "08:00", "08:30")).andExpect(status().isOk());

        enregistrer(enseignant, cases(lundi.plusDays(1), "10:00"))
                .andExpect(jsonPath("$.jours[0].cochees", hasSize(0)))
                .andExpect(jsonPath("$.jours[1].cochees", contains("10:00:00")));
        enregistrer(enseignant, "{\"cases\":[]}")
                .andExpect(jsonPath("$.jours[1].cochees", hasSize(0)));
        assertThat(disponibilites.count()).isZero();
    }

    @Test
    void lesPlagesSontConserveesQuandLaPeriodeChangeEtIgnoreesHorsDesCreneaux() throws Exception {
        definir(rt, lundi, lundi, 45, "08:00", "12:00", null, null, false);
        enregistrer(enseignant, cases(lundi, "08:00", "08:30")).andExpect(status().isOk());

        // La période passe à la semaine suivante : la plage du premier lundi est gardée mais ignorée.
        LocalDate suivant = lundi.plusDays(7);
        definir(rt, suivant, suivant, 45, "08:00", "12:00", null, null, true);
        mockMvc.perform(get(URL).with(role(enseignant)))
                .andExpect(jsonPath("$.jours[*].date", contains(suivant.toString())))
                .andExpect(jsonPath("$.jours[0].cochees", hasSize(0)))
                .andExpect(jsonPath("$.plagesIgnorees").value(1));

        // Saisir sur le nouveau jour ne touche pas à l'ancien.
        enregistrer(enseignant, cases(suivant, "10:00")).andExpect(jsonPath("$.plagesIgnorees").value(1));
        assertThat(disponibilites.count()).isEqualTo(2);

        // La période revient : l'ancienne saisie compte de nouveau.
        definir(rt, lundi, lundi, 45, "08:00", "12:00", null, null, true);
        mockMvc.perform(get(URL).with(role(enseignant)))
                .andExpect(jsonPath("$.jours[0].cochees", contains("08:00:00", "08:30:00")))
                .andExpect(jsonPath("$.plagesIgnorees").value(1));
    }

    @Test
    void laSaisieEstFacultativePourUnEncadrantExterne() throws Exception {
        definir(rt, lundi, lundi, 45, "08:00", "12:00", null, null, false);

        mockMvc.perform(get(URL).with(role(externe))).andExpect(jsonPath("$.facultatif").value(true));
        enregistrer(externe, cases(lundi, "09:00")).andExpect(status().isOk())
                .andExpect(jsonPath("$.jours[0].cochees", contains("09:00:00")));
    }

    @Test
    void uneCaseHorsDeLaGrilleEstRefusee() throws Exception {
        definir(rt, lundi, lundi, 45, "08:00", "12:00", null, null, false);

        enregistrer(enseignant, cases(lundi, "12:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("n'est pas proposé")));
        enregistrer(enseignant, cases(lundi.plusDays(1), "08:00")).andExpect(status().isBadRequest());
        enregistrer(enseignant, cases(lundi, "08:15")).andExpect(status().isBadRequest());
        assertThat(disponibilites.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = { "ADMINISTRATEUR", "ETUDIANT" })
    void lesAutresRolesNOntPasDeDisponibilites(String autre) throws Exception {
        mockMvc.perform(get(URL).with(jwt().jwt(j -> j.subject(enseignant.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + autre)))).andExpect(status().isForbidden());
    }

    @Test
    void sansConnexionLAccesEstRefuse() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    private void definir(Filiere f, LocalDate debut, LocalDate fin, int duree, String heureDebut, String heureFin,
            String pauseDebut, String pauseFin, boolean remplacer) {
        periodes.definir(responsable.getId(), f.getId(), new DemandePeriode(debut, fin, LocalTime.parse(heureDebut),
                LocalTime.parse(heureFin), duree, SEMAINE, pauseDebut == null ? null : LocalTime.parse(pauseDebut),
                pauseFin == null ? null : LocalTime.parse(pauseFin), remplacer));
    }

    private ResultActions enregistrer(Utilisateur u, String corps) throws Exception {
        return mockMvc.perform(put(URL).with(role(u)).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static String cases(LocalDate jour, String... debuts) {
        return "{\"cases\":[" + java.util.Arrays.stream(debuts)
                .map(d -> "{\"date\":\"" + jour + "\",\"debut\":\"" + d + "\"}")
                .collect(Collectors.joining(",")) + "]}";
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
