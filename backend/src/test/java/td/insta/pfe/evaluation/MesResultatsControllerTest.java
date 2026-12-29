package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-53 : l'étudiant lit sa note finale et la moyenne du jury par critère, après la publication seulement.
 * « Annuaire » (binôme) a trois jurés et trois critères ; ses moyennes arrondies redonnent 14,32 alors que
 * la note finale est 14,33. « Capteurs », de Hawa, n'est pas noté.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MesResultatsControllerTest {

    private static final String URL = "/api/soutenances/mes-resultats";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private Utilisateur brahim;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur nour;
    private Utilisateur abdel;
    private Utilisateur fatime;
    private Utilisateur hawa;
    private AnneeUniversitaire annee;
    private Filiere rt;
    private Long annuaire;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        kaltouma = compte("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        mariam = compte("Moussa", "Mariam", Role.ENSEIGNANT);
        idriss = compte("Saleh", "Idriss", Role.ENSEIGNANT);
        nour = compte("Hissein", "Nour", Role.ENCADRANT_EXTERNE);
        abdel = compte("Mahamat", "Abdel", Role.ETUDIANT);
        fatime = compte("Ali", "Fatimé", Role.ETUDIANT);
        hawa = compte("Ahmat", "Hawa", Role.ETUDIANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        annee = garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        em.flush();
        jdbc.update("update annee_universitaire set active = true where id = ?", annee.getId());
        em.refresh(annee);
        garder(new GrilleEvaluation(rt, annee, brahim, List.of(new LigneGrille(null, "Travail réalisé", 30),
                new LigneGrille(null, "Rapport écrit", 40), new LigneGrille(null, "Présentation orale", 30))));
        annuaire = PlanningsEssai.avecJury(em, rt, annee, projet("Annuaire", GroupesEssai.binome(annee, rt, abdel,
                fatime)), brahim, Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.RAPPORTEUR, mariam,
                        RoleJury.ENCADRANT, idriss), true);
        PlanningsEssai.ajouter(em, annuaire, projet("Capteurs", new Groupe(annee, rt, hawa)),
                Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.RAPPORTEUR, mariam));
        for (Utilisateur e : List.of(abdel, hawa)) {
            jdbc.update("insert into profil_etudiant (utilisateur_id, matricule, filiere_id) values (?, ?, ?)",
                    e.getId(), "RT-FICTIF-" + e.getPrenom(), rt.getId());
        }
    }

    @Test
    void lEtudiantLitLaNoteFinaleLePoidsEtLaMoyenneDuJuryParCritere() throws Exception {
        toutNoter();
        valider();
        publier();

        String corps = envoyer(abdel, get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].soutenanceId").value(annuaire))
                .andExpect(jsonPath("$[0].noteFinale").value(14.33))
                .andExpect(jsonPath("$[0].publieLe").isNotEmpty())
                .andExpect(jsonPath("$[0].criteres[*].libelle",
                        contains("Travail réalisé", "Rapport écrit", "Présentation orale")))
                .andExpect(jsonPath("$[0].criteres[*].ponderation", contains(30, 40, 30)))
                .andExpect(jsonPath("$[0].criteres[*].moyenne", contains(14.83, 16.25, 11.25)))
                .andReturn().getResponse().getContentAsString();

        // Seulement ces champs : ni juré, ni note d'un juré, ni validation.
        Map<String, Object> resultat = JsonPath.read(corps, "$[0]");
        assertThat(resultat).containsOnlyKeys("soutenanceId", "noteFinale", "publieLe", "criteres");
        Map<String, Object> critere = JsonPath.read(corps, "$[0].criteres[0]");
        assertThat(critere).containsOnlyKeys("libelle", "ponderation", "moyenne");
        assertThat(corps).doesNotContain("Kaltouma", "Mariam", "Idriss", "Brahim", "17.75", "10.25", "16.75", "13.5");
        // Les deux membres du binôme lisent exactement la même chose ; un autre étudiant, rien.
        assertThat(corps(fatime, URL)).isEqualTo(corps);
        assertThat(corps(hawa, URL)).isEqualTo("[]");
    }

    /** Aucun indice : toutes les réponses restent identiques, quel que soit l'état des notes. */
    @Test
    void avantLaPublicationLesReponsesSontIdentiquesQuelQueSoitLEtatDesNotes() throws Exception {
        List<String> sansNote = reponses();
        assertThat(sansNote.getFirst()).isEqualTo("[]");
        String soutenances = sansNote.get(1);
        assertThat(JsonPath.<Integer>read(soutenances, "$[0].soutenanceId")).isEqualTo(annuaire.intValue());
        assertThat(JsonPath.<Boolean>read(sansNote.get(2), "$.resultatPublie")).isFalse();

        toutNoter();
        assertThat(reponses()).as("notées").isEqualTo(sansNote);
        valider();
        assertThat(reponses()).as("validées").isEqualTo(sansNote);
        poster("/api/soutenances/" + annuaire + "/validation/annulation", "{\"validationId\":" + jdbc.queryForObject(
                "select id from validation_notes where active", Long.class) + ",\"motif\":\"Motif fictif assez long\"}");
        assertThat(reponses()).as("validation annulée").isEqualTo(sansNote);
        valider();

        publier();
        List<String> publie = reponses();
        assertThat(publie.getFirst()).contains("14.33");
        // L'identifiant de la soutenance était déjà là : cette réponse ne change pas.
        assertThat(publie.get(1)).isEqualTo(soutenances);
        // Le tableau de bord ne change que par l'indicateur, sans aucune note.
        assertThat(publie.get(2)).isEqualTo(sansNote.get(2).replace("\"resultatPublie\":false",
                "\"resultatPublie\":true"));
        envoyer(hawa, get("/api/tableau-de-bord/etudiant")).andExpect(jsonPath("$.resultatPublie").value(false));
    }

    /** La note lue est celle enregistrée à la validation, même si le calcul donnait autre chose. */
    @Test
    void laNoteFigeeNEstPasRecalculee() throws Exception {
        toutNoter();
        valider();
        publier();
        jdbc.update("update validation_notes set note_finale = 12.34 where active");

        envoyer(abdel, get(URL)).andExpect(jsonPath("$[0].noteFinale").value(12.34))
                .andExpect(jsonPath("$[0].criteres[*].moyenne", contains(14.83, 16.25, 11.25)));
    }

    @Test
    void lIdentiteVientDuJetonEtLesAutresRolesNOntPasCettePage() throws Exception {
        toutNoter();
        valider();
        publier();

        assertThat(envoyer(hawa, get(URL).param("etudiantId", abdel.getId().toString())
                .param("soutenanceId", annuaire.toString())).andReturn().getResponse().getContentAsString())
                .isEqualTo("[]");
        for (Utilisateur u : List.of(brahim, admin, kaltouma, nour)) {
            envoyer(u, get(URL)).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    /** Seulement un planning publié ; le résultat reste lisible quand l'année n'est plus active (US-54). */
    @Test
    void sansPlanningPublieIlNYARienEtLeResultatResteApresLAnnee() throws Exception {
        toutNoter();
        valider();
        publier();
        jdbc.update("update planning set publie_le = null, publie_par_id = null");
        assertThat(corps(abdel, URL)).isEqualTo("[]");
        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ?", brahim.getId());
        assertThat(corps(abdel, URL)).contains("14.33");
        jdbc.update("update annee_universitaire set active = null");
        assertThat(corps(abdel, URL)).contains("14.33");
    }

    // ---------------------------------------------------------------------------------------------

    /** Ce que l'étudiant peut lire : son résultat, ses soutenances, son tableau de bord. */
    private List<String> reponses() throws Exception {
        return List.of(corps(abdel, URL), corps(abdel, "/api/soutenances/mes-soutenances"),
                corps(abdel, "/api/tableau-de-bord/etudiant"));
    }

    private String corps(Utilisateur u, String adresse) throws Exception {
        return envoyer(u, get(adresse)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private void toutNoter() {
        noter(kaltouma, "11.5", "17.75", "10.25");
        noter(mariam, "16", "16.75", "10");
        noter(idriss, "17", "14.25", "13.5");
    }

    private void noter(Utilisateur jure, String... valeurs) {
        em.flush();
        em.clear();
        var membre = em.find(Soutenance.class, annuaire).getMembres().stream()
                .filter(m -> m.getUtilisateur().getId().equals(jure.getId())).findFirst().orElseThrow();
        List<Critere> criteres = em.createQuery("select g from GrilleEvaluation g", GrilleEvaluation.class)
                .getSingleResult().getCriteres();
        for (int i = 0; i < valeurs.length; i++) {
            garder(new Note(membre, criteres.get(i), new BigDecimal(valeurs[i]), Instant.now()));
        }
    }

    private void valider() throws Exception {
        poster("/api/soutenances/" + annuaire + "/validation", "{\"versionNotes\":0}");
    }

    private void publier() throws Exception {
        String adresse = "/api/filieres/" + rt.getId() + "/publication-resultats";
        poster(adresse, "{\"liste\":\"" + JsonPath.read(corps(brahim, adresse), "$.liste") + "\"}");
    }

    private void poster(String adresse, String corps) throws Exception {
        envoyer(brahim, post(adresse).contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isOk());
    }

    private ResultActions envoyer(Utilisateur u, MockHttpServletRequestBuilder requete) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(requete.with(jwt()
                .jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    private Projet projet(String titre, Groupe groupe) {
        Sujet s = new Sujet(idriss, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(brahim);
        return garder(new Projet(garder(groupe), garder(s)));
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return garder(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
