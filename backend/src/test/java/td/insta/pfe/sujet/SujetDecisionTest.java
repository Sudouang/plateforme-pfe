package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import com.jayway.jsonpath.JsonPath;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.SujetService.SujetDecide;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** US-16 : l'auteur soumet son sujet, le responsable d'une filière visée le valide ou le refuse. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class SujetDecisionTest {

    private static final String NON_ACTIVE = "L'année 2025-2026" + AnneesArchivees.NON_ACTIVE;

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
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationEvents evenements;

    private Long auteurId;
    private Long respGlId;
    private Long respRtId;
    private Long respAutreId;
    private Long gl;
    private Long rt;
    private Long sansResponsable;
    private Long responsableSimpleEnseignant;
    private Long sujetId;

    @BeforeEach
    void preparer() throws Exception {
        auteurId = personne("Ousmane", "Brahim", "o.brahim@insta.td", Role.ENSEIGNANT).getId();
        Utilisateur respGl = personne("Mahamat", "Zara", "z.mahamat@insta.td", Role.RESPONSABLE);
        Utilisateur respRt = personne("Idriss", "Ali", "a.idriss@insta.td", Role.RESPONSABLE);
        Utilisateur respAutre = personne("Saleh", "Amina", "a.saleh@insta.td", Role.RESPONSABLE);
        Utilisateur simple = personne("Djimet", "Paul", "p.djimet@insta.td", Role.ENSEIGNANT);
        respGlId = respGl.getId();
        respRtId = respRt.getId();
        respAutreId = respAutre.getId();
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filiere("GL", "Génie logiciel", gi, respGl);
        rt = filiere("RT", "Réseaux et télécommunications", gi, respRt);
        filiere("IA", "Intelligence artificielle", gi, respAutre);
        sansResponsable = filiere("SI", "Systèmes d'information", gi, null);
        responsableSimpleEnseignant = filiere("MI", "Maintenance informatique", gi, simple);
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
        sujetId = proposer(auteur(), "Suivi des stocks", gl, rt);
    }

    /** US-54 : modifier, retirer, soumettre, valider et refuser attendent que l'année redevienne active. */
    @Test
    void lesActionsSurUnSujetSontReserveesALAnneeActive() throws Exception {
        Long autre = proposer(auteur(), "Messagerie interne", gl);
        Long soumis = proposer(auteur(), "Annuaire", gl);
        Long second = proposer(auteur(), "Supervision", gl);
        soumettre(soumis);
        soumettre(second);
        List<MockHttpServletRequestBuilder> actions = List.of(
                put("/api/sujets/" + sujetId).with(auteur()).contentType(MediaType.APPLICATION_JSON)
                        .content(corps("Suivi corrigé", gl, rt)),
                post("/api/sujets/" + sujetId + "/soumission").with(auteur()),
                delete("/api/sujets/" + autre).with(auteur()),
                post("/api/sujets/" + soumis + "/validation").with(responsable(respGlId)),
                post("/api/sujets/" + second + "/refus").with(responsable(respGlId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"Motif fictif\"}"));

        rendreActive(false);
        for (MockHttpServletRequestBuilder action : actions) {
            mockMvc.perform(action).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value(NON_ACTIVE));
        }
        rendreActive(true);
        for (MockHttpServletRequestBuilder action : actions) {
            mockMvc.perform(action).andExpect(status().is2xxSuccessful());
        }
    }

    /** US-54 : l'auteur garde ses anciens sujets, mais la liste « à valider » ne montre que l'année active. */
    @Test
    void horsDeLAnneeActiveLaFicheExpliqueEtLaListeAValiderEstVide() throws Exception {
        Long soumis = proposer(auteur(), "Annuaire", gl);
        soumettre(soumis);
        mockMvc.perform(get("/api/sujets/" + soumis).with(responsable(respGlId)))
                .andExpect(jsonPath("$.decidable").value(true))
                .andExpect(jsonPath("$.raisonVerrou", nullValue()));

        rendreActive(false);
        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respGlId)))
                .andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/sujets/mes-sujets").with(auteur()))
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/api/sujets/" + sujetId).with(auteur()))
                .andExpect(jsonPath("$.modifiable").value(false))
                .andExpect(jsonPath("$.soumettable").value(false))
                .andExpect(jsonPath("$.raisonVerrou").value(NON_ACTIVE));
        mockMvc.perform(get("/api/sujets/" + soumis).with(responsable(respGlId)))
                .andExpect(jsonPath("$.decidable").value(false))
                .andExpect(jsonPath("$.raisonVerrou").value(NON_ACTIVE));

        AnneeUniversitaire annee = annees.findAll().getFirst();
        AnneesArchivees.archiver(em, jdbc, annee, utilisateurs.findById(respGlId).orElseThrow());
        mockMvc.perform(get("/api/sujets/" + sujetId).with(auteur()))
                .andExpect(jsonPath("$.raisonVerrou").value("L'année 2025-2026" + AnneesArchivees.REFUS));
    }

    private void rendreActive(boolean active) {
        AnneesArchivees.rendreActive(em, jdbc, annees.findAll().getFirst(), active);
    }

    @Test
    void lAuteurSoumetSonBrouillon() throws Exception {
        mockMvc.perform(post("/api/sujets/" + sujetId + "/soumission").with(auteur()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("SOUMIS"))
                .andExpect(jsonPath("$.dateSoumission", notNullValue()))
                .andExpect(jsonPath("$.modifiable").value(false))
                .andExpect(jsonPath("$.soumettable").value(false))
                .andExpect(jsonPath("$.decidable").value(false));

        mockMvc.perform(post("/api/sujets/" + sujetId + "/soumission").with(auteur()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce sujet est déjà soumis : il attend la décision du responsable."));
    }

    @Test
    void unBrouillonResteInvisibleDuResponsable() throws Exception {
        mockMvc.perform(get("/api/sujets/" + sujetId).with(auteur()))
                .andExpect(jsonPath("$.soumettable").value(true));
        mockMvc.perform(get("/api/sujets/" + sujetId).with(responsable(respGlId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(responsable(respGlId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respGlId)))
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void sansResponsableCapableDeDeciderLaSoumissionEstRefusee() throws Exception {
        Long orphelin = proposer(auteur(), "Sans responsable", sansResponsable, responsableSimpleEnseignant);
        mockMvc.perform(post("/api/sujets/" + orphelin + "/soumission").with(auteur()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Aucune des filières visées n'a de responsable pour "
                        + "valider ce sujet : contactez l'administrateur."));
    }

    @Test
    void lesResponsablesDesFilieresViseesVoientLeSujetSoumis() throws Exception {
        soumettre(sujetId);
        Long second = proposer(auteur(), "Messagerie interne", rt);
        soumettre(second);

        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respGlId)))
                .andExpect(jsonPath("$[*].titre", contains("Suivi des stocks")))
                .andExpect(jsonPath("$[0].auteur.nom").value("Ousmane"))
                .andExpect(jsonPath("$[0].filieres[*].code", contains("GL", "RT")))
                .andExpect(jsonPath("$[0].dejaRefuse").value(false));
        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respRtId)))
                .andExpect(jsonPath("$[*].titre", contains("Suivi des stocks", "Messagerie interne")));
        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respAutreId)))
                .andExpect(jsonPath("$", empty()));

        mockMvc.perform(get("/api/sujets/" + sujetId).with(responsable(respRtId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decidable").value(true))
                .andExpect(jsonPath("$.modifiable").value(false));
        mockMvc.perform(get("/api/sujets/" + sujetId).with(responsable(respAutreId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void unSeulResponsableValidePourToutesLesFilieres() throws Exception {
        soumettre(sujetId);
        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(responsable(respGlId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.decideur.nom").value("Mahamat"))
                .andExpect(jsonPath("$.dateDecision", notNullValue()))
                .andExpect(jsonPath("$.decidable").value(false));

        assertThat(evenements.stream(SujetDecide.class)).singleElement().satisfies(e -> {
            assertThat(e.valide()).isTrue();
            assertThat(e.email()).isEqualTo("o.brahim@insta.td");
            assertThat(e.titre()).isEqualTo("Suivi des stocks");
        });

        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(responsable(respRtId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce sujet n'attend plus de décision : "
                        + "il a déjà été traité ou retiré de la validation."));
        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respRtId)))
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void leRefusExigeUnMotifPuisLAuteurCorrigeEtResoumet() throws Exception {
        soumettre(sujetId);
        refus(sujetId, respRtId, "   ").andExpect(status().isBadRequest());
        refus(sujetId, respRtId, "x".repeat(1001)).andExpect(status().isBadRequest());

        refus(sujetId, respRtId, "  Objectifs trop vagues.  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REFUSE"))
                .andExpect(jsonPath("$.motifRefus").value("Objectifs trop vagues."))
                .andExpect(jsonPath("$.decideur.nom").value("Idriss"));
        assertThat(evenements.stream(SujetDecide.class)).singleElement().satisfies(e -> {
            assertThat(e.valide()).isFalse();
            assertThat(e.motif()).isEqualTo("Objectifs trop vagues.");
        });

        mockMvc.perform(post("/api/sujets/" + sujetId + "/soumission").with(auteur()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Corrigez d'abord ce sujet refusé : l'enregistrer le remet en brouillon."));

        mockMvc.perform(put("/api/sujets/" + sujetId).with(auteur()).contentType(MediaType.APPLICATION_JSON)
                .content(corps("Suivi des stocks, objectifs précisés", gl, rt)))
                .andExpect(jsonPath("$.statut").value("BROUILLON"));
        soumettre(sujetId);
        mockMvc.perform(get("/api/sujets/a-valider").with(responsable(respGlId)))
                .andExpect(jsonPath("$[0].dejaRefuse").value(true));

        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(responsable(respGlId)))
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.motifRefus", nullValue()));
    }

    @Test
    void unResponsablePeutDeciderDeSonPropreSujet() throws Exception {
        Long sien = proposer(responsable(respGlId), "Sujet du responsable", gl);
        mockMvc.perform(post("/api/sujets/" + sien + "/soumission").with(responsable(respGlId)))
                .andExpect(jsonPath("$.decidable").value(true));
        mockMvc.perform(post("/api/sujets/" + sien + "/validation").with(responsable(respGlId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VALIDE"));
    }

    @Test
    void lesDroitsSontVerifies() throws Exception {
        soumettre(sujetId);
        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(auteur()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/sujets/a-valider").with(auteur())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(responsable(respAutreId)))
                .andExpect(status().isNotFound());
        refus(sujetId, respAutreId, "Hors de ma filière").andExpect(status().isNotFound());
        mockMvc.perform(post("/api/sujets/999999/validation").with(responsable(respGlId)))
                .andExpect(status().isNotFound());

        Long autre = proposer(auteur(), "Autre brouillon", gl);
        mockMvc.perform(post("/api/sujets/" + autre + "/soumission").with(role("ETUDIANT", auteurId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/sujets/" + autre + "/soumission").with(responsable(respGlId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void lEntiteImposeLesTransitions() {
        Utilisateur r = utilisateurs.findById(respGlId).orElseThrow();
        Sujet s = new Sujet(r, null, new Sujet.Contenu("T", "D", "O", null, "Dom", 1,
                java.util.List.of(), java.util.List.of()));
        assertThatThrownBy(() -> s.valider(r)).isInstanceOf(IllegalStateException.class);
        s.soumettre();
        assertThatThrownBy(() -> s.refuser(r, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(s::soumettre).isInstanceOf(IllegalStateException.class);
    }

    // ---------- Outils ----------

    private Utilisateur personne(String nom, String prenom, String email, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom, email, "x", role));
    }

    private Long filiere(String code, String nom, Departement d, Utilisateur responsable) {
        return filieres.save(new Filiere(code, nom, Niveau.LICENCE, d, responsable)).getId();
    }

    private Long proposer(RequestPostProcessor qui, String titre, Long... filiereIds) throws Exception {
        String reponse = mockMvc.perform(post("/api/sujets").with(qui).contentType(MediaType.APPLICATION_JSON)
                .content(corps(titre, filiereIds))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private void soumettre(Long id) throws Exception {
        mockMvc.perform(post("/api/sujets/" + id + "/soumission").with(auteur())).andExpect(status().isOk());
    }

    private ResultActions refus(Long id, Long responsableId, String motif) throws Exception {
        return mockMvc.perform(post("/api/sujets/" + id + "/refus").with(responsable(responsableId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"" + motif + "\"}"));
    }

    private static String corps(String titre, Long... filiereIds) {
        StringBuilder ids = new StringBuilder();
        for (Long id : filiereIds) {
            ids.append(ids.isEmpty() ? "" : ",").append(id);
        }
        return """
                {"titre":"%s","description":"Une description","objectifs":"Des objectifs",
                 "domaine":"Génie logiciel","nbEtudiants":1,"filiereIds":[%s],"technologies":[]}
                """.formatted(titre, ids);
    }

    private RequestPostProcessor auteur() {
        return role("ENSEIGNANT", auteurId);
    }

    private static RequestPostProcessor responsable(Long id) {
        return role("RESPONSABLE", id);
    }

    private static RequestPostProcessor role(String role, Long id) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
