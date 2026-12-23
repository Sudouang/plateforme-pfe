package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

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
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-39 : le responsable de filière définit la période et la durée des soutenances ; les créneaux
 * sont générés (par défaut 45 min, de 8 h à 17 h, du lundi au vendredi, sans pause).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PeriodeControllerTest {

    private static final String SEMAINE = "[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\"]";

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
    private CreneauRepository creneaux;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur enseignant;
    private Filiere gl;
    private Filiere rt;
    private AnneeUniversitaire annee;
    /** Le premier lundi qui suit d'au moins une semaine le début de l'année. */
    private LocalDate lundi;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));
        enseignant = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x",
                Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    @Test
    void leResponsableVoitSaFiliereSansPeriodeEtLesValeursParDefaut() throws Exception {
        mockMvc.perform(get("/api/soutenances/periodes").with(role("RESPONSABLE", responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                .andExpect(jsonPath("$.defauts.dureeMinutes").value(45))
                .andExpect(jsonPath("$.defauts.heureDebut").value("08:00:00"))
                .andExpect(jsonPath("$.defauts.heureFin").value("17:00:00"))
                .andExpect(jsonPath("$.defauts.jours", contains("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY",
                        "FRIDAY")))
                .andExpect(jsonPath("$.defauts.joursMax").value(31))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].periode", nullValue()))
                .andExpect(jsonPath("$.filieres[0].creneaux", hasSize(0)));

        mockMvc.perform(get("/api/soutenances/periodes").with(role("ADMINISTRATEUR", admin)))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL", "RT")));
    }

    @Test
    void genereLesCreneauxParDefautSurUneSemaine() throws Exception {
        definir(responsable, rt, periode(lundi, lundi.plusDays(6), null, null, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.dureeMinutes").value(45))
                .andExpect(jsonPath("$.periode.decideur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.periode.pauseDebut", nullValue()))
                .andExpect(jsonPath("$.creneaux", hasSize(60)))
                .andExpect(jsonPath("$.creneaux[0].date").value(lundi.toString()))
                .andExpect(jsonPath("$.creneaux[0].heureDebut").value("08:00:00"))
                .andExpect(jsonPath("$.creneaux[0].heureFin").value("08:45:00"))
                .andExpect(jsonPath("$.creneaux[59].date").value(lundi.plusDays(4).toString()))
                .andExpect(jsonPath("$.creneaux[59].heureFin").value("17:00:00"));

        mockMvc.perform(get("/api/soutenances/periodes").with(role("RESPONSABLE", responsable)))
                .andExpect(jsonPath("$.filieres[0].periode.dateDebut").value(lundi.toString()))
                .andExpect(jsonPath("$.filieres[0].creneaux", hasSize(60)));
    }

    @Test
    void avecUnePauseDeMidiAucunCreneauNeLaChevauche() throws Exception {
        definir(responsable, rt, periode(lundi, lundi, "12:00", "13:00", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.pauseDebut").value("12:00:00"))
                .andExpect(jsonPath("$.periode.pauseFin").value("13:00:00"))
                .andExpect(jsonPath("$.creneaux", hasSize(10)))
                .andExpect(jsonPath("$.creneaux[4].heureFin").value("11:45:00"))
                .andExpect(jsonPath("$.creneaux[5].heureDebut").value("13:00:00"))
                .andExpect(jsonPath("$.creneaux[*].heureDebut", everyItem(not("12:00:00"))));
    }

    @Test
    void leSamediPeutEtreRetenu() throws Exception {
        String demande = periode(lundi, lundi.plusDays(6), null, null, false).replace(SEMAINE, "[\"SATURDAY\"]");
        definir(responsable, rt, demande)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.jours", contains("SATURDAY")))
                .andExpect(jsonPath("$.creneaux", hasSize(12)))
                .andExpect(jsonPath("$.creneaux[0].date").value(lundi.plusDays(5).toString()));
    }

    @Test
    void regenererDemandeUneConfirmationPuisRemplaceLesCreneaux() throws Exception {
        definir(responsable, rt, periode(lundi, lundi.plusDays(6), null, null, false)).andExpect(status().isOk());

        // Sans confirmation : rien ne change.
        definir(responsable, rt, periode(lundi, lundi, null, null, false))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La filière RT a déjà 60 créneaux : confirmez pour les remplacer."));
        assertThat(creneaux.count()).isEqualTo(60);

        // Avec confirmation : les anciens créneaux sont remplacés.
        definir(responsable, rt, periode(lundi, lundi, "12:00", "13:00", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creneaux", hasSize(10)));
        assertThat(creneaux.count()).isEqualTo(10);
    }

    @Test
    void refuseUnePeriodeHorsDeLAnneeActive() throws Exception {
        definir(responsable, rt, periode(annee.getDateFin().minusDays(2), annee.getDateFin().plusDays(2), null,
                null, false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith(
                        "La période doit être comprise dans l'année " + annee.getLibelle())));
        definir(responsable, rt, periode(annee.getDateDebut().minusDays(1), annee.getDateDebut().plusDays(2), null,
                null, false))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refuseUnePeriodeTropLongueParGardeFou() throws Exception {
        definir(responsable, rt, periode(lundi, lundi.plusDays(31), null, null, false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La période ne peut pas dépasser 31 jours."));
        // 31 jours exactement sont acceptés.
        definir(responsable, rt, periode(lundi, lundi.plusDays(30), null, null, false))
                .andExpect(status().isOk());
    }

    @Test
    void refuseDesReglagesIncoherents() throws Exception {
        definir(responsable, rt, periode(lundi.plusDays(2), lundi, null, null, false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La date de fin doit suivre la date de début."));
        definir(responsable, rt, periode(lundi, lundi, null, null, false).replace("\"heureFin\":\"17:00\"",
                "\"heureFin\":\"08:00\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("L'heure de fin de la journée doit suivre l'heure de début."));
        definir(responsable, rt, periode(lundi, lundi, "12:00", null, false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Indiquez le début et la fin de la pause de midi, ou aucun des deux."));
        definir(responsable, rt, periode(lundi, lundi, "13:00", "12:00", false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La fin de la pause de midi doit suivre son début."));
        definir(responsable, rt, periode(lundi, lundi, "07:00", "08:30", false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "La pause de midi doit être comprise dans la journée de soutenances."));
        // Un lundi seul avec seulement le samedi coché : aucun créneau.
        definir(responsable, rt, periode(lundi, lundi, null, null, false).replace(SEMAINE, "[\"SATURDAY\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Ces réglages ne donnent aucun créneau : vérifiez les jours cochés, les heures et la durée."));
        definir(responsable, rt, periode(lundi, lundi, null, null, false).replace(SEMAINE, "[]"))
                .andExpect(status().isBadRequest());
        assertThat(creneaux.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {14, 241})
    void refuseUneDureeHorsDesGardeFous(int duree) throws Exception {
        definir(responsable, rt, periode(lundi, lundi, null, null, false).replace("\"dureeMinutes\":45",
                "\"dureeMinutes\":" + duree))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "La durée d'une soutenance doit être comprise entre 15 et 240 minutes."));
    }

    @Test
    void chacunNAgitQueSurSesFilieres() throws Exception {
        // GL n'est pas dans le périmètre du responsable de RT : introuvable, pour ne rien révéler.
        definir(responsable, gl, periode(lundi, lundi, null, null, false)).andExpect(status().isNotFound());
        definir(admin, gl, periode(lundi, lundi, null, null, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.decideur").value("Idriss Saleh"));

        mockMvc.perform(get("/api/soutenances/periodes").with(role("ENSEIGNANT", enseignant)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/soutenances/periodes/" + rt.getId()).with(role("ETUDIANT", enseignant))
                        .contentType(MediaType.APPLICATION_JSON).content(periode(lundi, lundi, null, null, false)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/soutenances/periodes")).andExpect(status().isUnauthorized());
    }

    // ---------- Outils ----------

    private ResultActions definir(Utilisateur u, Filiere f, String corps) throws Exception {
        String role = u.getRole().name();
        return mockMvc.perform(put("/api/soutenances/periodes/" + f.getId()).with(role(role, u))
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static String periode(LocalDate debut, LocalDate fin, String pauseDebut, String pauseFin,
            boolean remplacer) {
        return "{\"dateDebut\":\"" + debut + "\",\"dateFin\":\"" + fin + "\",\"heureDebut\":\"08:00\","
                + "\"heureFin\":\"17:00\",\"dureeMinutes\":45,\"jours\":" + SEMAINE + ","
                + "\"pauseDebut\":" + texte(pauseDebut) + ",\"pauseFin\":" + texte(pauseFin)
                + ",\"remplacer\":" + remplacer + "}";
    }

    private static String texte(String valeur) {
        return valeur == null ? "null" : "\"" + valeur + "\"";
    }

    private static RequestPostProcessor role(String role, Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
