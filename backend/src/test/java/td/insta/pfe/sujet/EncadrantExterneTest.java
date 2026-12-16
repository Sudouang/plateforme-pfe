package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.compte.ProfilExterneRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.SujetService.SujetDecide;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-19 : l'administrateur crée le compte d'un encadrant externe avec son entreprise ; l'encadrant
 * propose un sujet d'entreprise, qui suit le même circuit de validation que les autres.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class EncadrantExterneTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private ProfilEtudiantRepository profilsEtudiants;

    @Autowired
    private ProfilExterneRepository profilsExternes;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private ApplicationEvents evenements;

    private Long departementId;
    private Long gl;
    private Long respGlId;
    private Long etudiantId;

    @BeforeEach
    void preparer() {
        Utilisateur respGl = personne("Mahamat", "Zara", "z.mahamat@insta.td", Role.RESPONSABLE);
        respGlId = respGl.getId();
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        departementId = gi.getId();
        Filiere filiereGl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, respGl));
        gl = filiereGl.getId();
        Utilisateur etudiant = personne("Haroun", "Fatimé", "f.haroun@insta.td", Role.ETUDIANT);
        profilsEtudiants.save(new ProfilEtudiant(etudiant, "GL-2026-001", filiereGl));
        etudiantId = etudiant.getId();
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
    }

    // ---------- Compte ----------

    @Test
    void lAdministrateurCreeLeCompteAvecSonEntreprise() throws Exception {
        envoyer(post("/api/admin/utilisateurs"), externe("k.adoum@exemple-telecom.example", "  ", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Un encadrant externe doit indiquer son entreprise."));

        Long id = creerExterne("k.adoum@exemple-telecom.example", " Exemple Télécom SA ", "Chef de projet");
        mockMvc.perform(get("/api/admin/utilisateurs").param("role", "ENCADRANT_EXTERNE").with(admin()))
                .andExpect(jsonPath("$.contenu[0].entreprise").value("Exemple Télécom SA"))
                .andExpect(jsonPath("$.contenu[0].fonction").value("Chef de projet"));

        envoyer(put("/api/admin/utilisateurs/" + id), externe("k.adoum@exemple-telecom.example", "Exemple Télécom", " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entreprise").value("Exemple Télécom"))
                .andExpect(jsonPath("$.fonction", nullValue()));

        envoyer(put("/api/admin/utilisateurs/" + id), """
                {"nom":"Adoum","prenom":"Khalil","email":"k.adoum@exemple-telecom.example","role":"ENSEIGNANT",
                 "departementId":%d}
                """.formatted(departementId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entreprise", nullValue()));
        assertThat(profilsExternes.findById(id)).isEmpty();
    }

    // ---------- Sujet d'entreprise ----------

    @Test
    void leSujetDEntrepriseSuitLeCircuitDeValidation() throws Exception {
        Long externeId = creerExterne("k.adoum@exemple-telecom.example", "Exemple Télécom SA", null);
        RequestPostProcessor externe = role("ENCADRANT_EXTERNE", externeId);

        String reponse = mockMvc.perform(post("/api/sujets").with(externe)
                        .contentType(MediaType.APPLICATION_JSON).content(sujet("Supervision du réseau mobile")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entreprise").value("Exemple Télécom SA"))
                .andExpect(jsonPath("$.statut").value("BROUILLON"))
                .andReturn().getResponse().getContentAsString();
        Long sujetId = ((Number) JsonPath.read(reponse, "$.id")).longValue();

        mockMvc.perform(get("/api/sujets/mes-sujets").with(externe))
                .andExpect(jsonPath("$[*].titre", contains("Supervision du réseau mobile")));
        mockMvc.perform(get("/api/sujets/domaines").with(externe)).andExpect(status().isOk());
        mockMvc.perform(post("/api/sujets/" + sujetId + "/soumission").with(externe))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("SOUMIS"));

        mockMvc.perform(get("/api/sujets/a-valider").with(role("RESPONSABLE", respGlId)))
                .andExpect(jsonPath("$[0].titre").value("Supervision du réseau mobile"))
                .andExpect(jsonPath("$[0].entreprise").value("Exemple Télécom SA"));
        mockMvc.perform(post("/api/sujets/" + sujetId + "/validation").with(role("RESPONSABLE", respGlId)))
                .andExpect(jsonPath("$.statut").value("VALIDE"));
        assertThat(evenements.stream(SujetDecide.class)).singleElement()
                .satisfies(e -> assertThat(e.email()).isEqualTo("k.adoum@exemple-telecom.example"));

        RequestPostProcessor etudiant = role("ETUDIANT", etudiantId);
        mockMvc.perform(get("/api/sujets/catalogue").with(etudiant))
                .andExpect(jsonPath("$.sujets[0].entreprise").value("Exemple Télécom SA"));
        mockMvc.perform(get("/api/sujets/catalogue").param("texte", "exemple telecom").with(etudiant))
                .andExpect(jsonPath("$.sujets[*].titre", contains("Supervision du réseau mobile")));
        mockMvc.perform(get("/api/sujets/" + sujetId).with(etudiant))
                .andExpect(jsonPath("$.entreprise").value("Exemple Télécom SA"));

        RequestPostProcessor responsable = role("RESPONSABLE", respGlId);
        byte[] pdf = mockMvc.perform(get("/api/sujets/export/pdf").with(responsable))
                .andReturn().getResponse().getContentAsByteArray();
        PdfReader lecteur = new PdfReader(pdf);
        try {
            assertThat(new PdfTextExtractor(lecteur).getTextFromPage(1)).contains("Khalil Adoum")
                    .contains("(Exemple Télécom SA)");
        } finally {
            lecteur.close();
        }
        byte[] excel = mockMvc.perform(get("/api/sujets/export/excel").with(responsable))
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook classeur = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            Row entete = classeur.getSheetAt(0).getRow(0);
            int derniere = entete.getLastCellNum() - 1;
            assertThat(entete.getCell(derniere).getStringCellValue()).isEqualTo("Entreprise");
            assertThat(classeur.getSheetAt(0).getRow(1).getCell(derniere).getStringCellValue())
                    .isEqualTo("Exemple Télécom SA");
        }
    }

    @Test
    void lEncadrantExterneNAccedeQuASesSujets() throws Exception {
        Long externeId = creerExterne("k.adoum@exemple-telecom.example", "Exemple Télécom SA", null);
        RequestPostProcessor externe = role("ENCADRANT_EXTERNE", externeId);
        String reponse = mockMvc.perform(post("/api/sujets").with(role("RESPONSABLE", respGlId))
                        .contentType(MediaType.APPLICATION_JSON).content(sujet("Sujet de l'INSTA")))
                .andExpect(jsonPath("$.entreprise", nullValue()))
                .andReturn().getResponse().getContentAsString();
        Long sujetInterne = ((Number) JsonPath.read(reponse, "$.id")).longValue();
        mockMvc.perform(post("/api/sujets/" + sujetInterne + "/soumission").with(role("RESPONSABLE", respGlId)));
        mockMvc.perform(post("/api/sujets/" + sujetInterne + "/validation").with(role("RESPONSABLE", respGlId)))
                .andExpect(jsonPath("$.statut").value("VALIDE"));

        mockMvc.perform(get("/api/sujets/catalogue").with(externe)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/sujets/" + sujetInterne).with(externe)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sujets/a-valider").with(externe)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/sujets/export/excel").with(externe)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/sujets/mes-sujets").with(externe)).andExpect(jsonPath("$", empty()));
    }

    @Test
    void sansProfilLaPropositionEstRefusee() throws Exception {
        Long sansProfil = personne("Brahim", "Ali", "a.brahim@entreprise.example", Role.ENCADRANT_EXTERNE).getId();
        mockMvc.perform(post("/api/sujets").with(role("ENCADRANT_EXTERNE", sansProfil))
                        .contentType(MediaType.APPLICATION_JSON).content(sujet("Sans entreprise")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("n'indique pas votre entreprise")));
    }

    @Test
    void uneCorrectionDuNomDeLEntrepriseSeReporteALEnregistrement() throws Exception {
        Long externeId = creerExterne("k.adoum@exemple-telecom.example", "Exemple Telecom", null);
        RequestPostProcessor externe = role("ENCADRANT_EXTERNE", externeId);
        String reponse = mockMvc.perform(post("/api/sujets").with(externe)
                        .contentType(MediaType.APPLICATION_JSON).content(sujet("Supervision")))
                .andReturn().getResponse().getContentAsString();
        Long sujetId = ((Number) JsonPath.read(reponse, "$.id")).longValue();

        envoyer(put("/api/admin/utilisateurs/" + externeId), externe("k.adoum@exemple-telecom.example", "Exemple Télécom SA", null))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/sujets/" + sujetId).with(externe)
                        .contentType(MediaType.APPLICATION_JSON).content(sujet("Supervision du réseau")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entreprise").value("Exemple Télécom SA"));
    }

    // ---------- Outils ----------

    private Utilisateur personne(String nom, String prenom, String email, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom, email, "x", role));
    }

    private Long creerExterne(String email, String entreprise, String fonction) throws Exception {
        String reponse = envoyer(post("/api/admin/utilisateurs"), externe(email, entreprise, fonction))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ENCADRANT_EXTERNE"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private static String externe(String email, String entreprise, String fonction) {
        return """
                {"nom":"Adoum","prenom":"Khalil","email":"%s","role":"ENCADRANT_EXTERNE",
                 "entreprise":%s,"fonction":%s}
                """.formatted(email, texteJson(entreprise), texteJson(fonction));
    }

    private static String texteJson(String valeur) {
        return valeur == null ? "null" : "\"" + valeur + "\"";
    }

    private String sujet(String titre) {
        return """
                {"titre":"%s","description":"Une description","objectifs":"Des objectifs",
                 "domaine":"Réseaux","nbEtudiants":1,"filiereIds":[%d],"technologies":[]}
                """.formatted(titre, gl);
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder requete, String corps) throws Exception {
        return mockMvc.perform(requete.with(admin()).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("999999")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"));
    }

    private static RequestPostProcessor role(String role, Long id) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
