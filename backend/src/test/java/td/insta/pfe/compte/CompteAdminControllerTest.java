package td.insta.pfe.compte;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import td.insta.pfe.auth.JetonMotDePasseRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompteAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private JetonMotDePasseRepository jetons;

    private Long adminId;
    private Long departementId;
    private Long filiereId;

    @BeforeEach
    void preparer() {
        adminId = utilisateurs.save(new Utilisateur("Admin", "Chef", "chef@insta.td", "x",
                Role.ADMINISTRATEUR)).getId();
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        departementId = gi.getId();
        filiereId = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null)).getId();
    }

    @Test
    void creeUnEtudiantAvecSonProfil() throws Exception {
        envoyer(post("/api/admin/utilisateurs"), etudiant("Abakar", "abakar@insta.td", " gl-2026-001 "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ETUDIANT"))
                .andExpect(jsonPath("$.matricule").value("GL-2026-001"))
                .andExpect(jsonPath("$.filiereNom").value("Génie logiciel"))
                .andExpect(jsonPath("$.departementId").doesNotExist())
                .andExpect(jsonPath("$.actif").value(true));
    }

    @Test
    void laCreationPrepareUnLienDActivation() throws Exception {
        long avant = jetons.count();
        creer(etudiant("Haroun", "haroun@insta.td", "M7"));
        // L'e-mail lui-même part après validation de la transaction (voir MotDePasseControllerTest).
        assertThat(jetons.count()).isEqualTo(avant + 1);
    }

    @Test
    void renvoieLInvitation() throws Exception {
        Long id = creer(etudiant("Ali", "ali@insta.td", "M8"));
        mockMvc.perform(post("/api/admin/utilisateurs/" + id + "/invitation").with(admin()))
                .andExpect(status().isAccepted());
    }

    @Test
    void creeUnEnseignantAvecUneCapaciteParDefaut() throws Exception {
        envoyer(post("/api/admin/utilisateurs"), enseignant("Hassane", "hassane@insta.td", "ENSEIGNANT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.departementNom").value("Génie informatique"))
                .andExpect(jsonPath("$.grade").value("Maître-assistant"))
                .andExpect(jsonPath("$.capaciteEncadrement").value(5));
    }

    @Test
    void exigeLeProfilCorrespondantAuRole() throws Exception {
        envoyer(post("/api/admin/utilisateurs"),
                "{\"nom\":\"X\",\"prenom\":\"Y\",\"email\":\"x@insta.td\",\"role\":\"ETUDIANT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Un étudiant doit avoir un matricule et une filière."));
    }

    @Test
    void refuseUnEmailOuUnMatriculeDejaUtilise() throws Exception {
        envoyer(post("/api/admin/utilisateurs"), etudiant("A", "a@insta.td", "M1")).andExpect(status().isCreated());
        envoyer(post("/api/admin/utilisateurs"), etudiant("B", "A@INSTA.td", "M2"))
                .andExpect(status().isConflict());
        envoyer(post("/api/admin/utilisateurs"), etudiant("C", "c@insta.td", "m1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le matricule M1 est déjà attribué."));
    }

    @Test
    void changerLeRoleRemplaceLeProfil() throws Exception {
        Long id = creer(etudiant("Saleh", "saleh@insta.td", "M9"));
        envoyer(put("/api/admin/utilisateurs/" + id), enseignant("Saleh", "saleh@insta.td", "RESPONSABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RESPONSABLE"))
                .andExpect(jsonPath("$.matricule").doesNotExist())
                .andExpect(jsonPath("$.departementNom").value("Génie informatique"));

        // L'ancien matricule est libéré.
        envoyer(post("/api/admin/utilisateurs"), etudiant("Autre", "autre@insta.td", "M9"))
                .andExpect(status().isCreated());
    }

    @Test
    void unAdministrateurNePeutNiSeDesactiverNiChangerSonRole() throws Exception {
        envoyer(patch("/api/admin/utilisateurs/" + adminId + "/activation"), "{\"actif\":false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Vous ne pouvez pas désactiver votre propre compte."));
        envoyer(put("/api/admin/utilisateurs/" + adminId), enseignant("Admin", "chef@insta.td", "ENSEIGNANT"))
                .andExpect(status().isConflict());
    }

    @Test
    void leResponsableDUneFiliereResteEnseignantEtActif() throws Exception {
        Long id = creer(enseignant("Brahim", "brahim@insta.td", "ENSEIGNANT"));
        Filiere gl = filieres.findById(filiereId).orElseThrow();
        gl.modifier("GL", "Génie logiciel", Niveau.LICENCE, gl.getDepartement(), utilisateurs.getReferenceById(id));

        envoyer(patch("/api/admin/utilisateurs/" + id + "/activation"), "{\"actif\":false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Ce compte est responsable de : Génie logiciel. Désignez un autre responsable avant de "
                                + "désactiver ce compte."));
        envoyer(put("/api/admin/utilisateurs/" + id), etudiant("Brahim", "brahim@insta.td", "M5"))
                .andExpect(status().isConflict());
        // Passer d'enseignant à responsable reste possible.
        envoyer(put("/api/admin/utilisateurs/" + id), enseignant("Brahim", "brahim@insta.td", "RESPONSABLE"))
                .andExpect(status().isOk());
    }

    @Test
    void desactiveEtReactiveUnCompte() throws Exception {
        Long id = creer(etudiant("Issa", "issa@insta.td", "M3"));
        envoyer(patch("/api/admin/utilisateurs/" + id + "/activation"), "{\"actif\":false}")
                .andExpect(jsonPath("$.actif").value(false));
        envoyer(patch("/api/admin/utilisateurs/" + id + "/activation"), "{\"actif\":true}")
                .andExpect(jsonPath("$.actif").value(true));
    }

    @Test
    void rechercheParRoleEtParNom() throws Exception {
        creer(etudiant("Oumar", "oumar@insta.td", "M4"));
        creer(enseignant("Moussa", "moussa@insta.td", "ENSEIGNANT"));

        mockMvc.perform(get("/api/admin/utilisateurs").param("role", "ETUDIANT").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].nom").value("Oumar"))
                .andExpect(jsonPath("$.contenu[0].matricule").value("M4"));

        mockMvc.perform(get("/api/admin/utilisateurs").param("recherche", "MOUS").with(admin()))
                .andExpect(jsonPath("$.contenu", hasSize(1)))
                .andExpect(jsonPath("$.contenu[0].grade").value("Maître-assistant"));
    }

    @Test
    void trieLesComptesSurUneColonneDeLaListeFermeePuisSurLIdentifiant() throws Exception {
        // US-69 : deux homonymes ; l'identifiant les départage, d'une page à l'autre.
        Long premier = utilisateurs.save(new Utilisateur("Abakar", "Zara", "zara.abakar@insta.example", "x",
                Role.ETUDIANT)).getId();
        Long second = utilisateurs.save(new Utilisateur("Abakar", "Zara", "zara.abakar2@insta.example", "x",
                Role.ETUDIANT)).getId();
        Utilisateur inactif = new Utilisateur("Youssouf", "Ali", "ali.youssouf@insta.example", "x", Role.ENSEIGNANT);
        inactif.desactiver();
        utilisateurs.save(inactif);

        for (String sens : List.of("asc", "desc")) {
            List<Long> ids = new ArrayList<>();
            for (int page = 0; page < 2; page++) {
                String reponse = mockMvc.perform(get("/api/admin/utilisateurs").param("recherche", "abakar")
                                .param("tri", "nom").param("sens", sens).param("taille", "1")
                                .param("page", String.valueOf(page)).with(admin()))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();
                ids.add(((Number) JsonPath.read(reponse, "$.contenu[0].id")).longValue());
            }
            assertThat(ids).containsExactly(premier, second);
        }

        mockMvc.perform(get("/api/admin/utilisateurs").param("tri", "email").param("sens", "desc").with(admin()))
                .andExpect(jsonPath("$.contenu[*].email", contains("zara.abakar@insta.example",
                        "zara.abakar2@insta.example", "chef@insta.td", "ali.youssouf@insta.example")));
        mockMvc.perform(get("/api/admin/utilisateurs").param("tri", "STATUT").with(admin()))
                .andExpect(jsonPath("$.contenu[0].email").value("ali.youssouf@insta.example"));
        mockMvc.perform(get("/api/admin/utilisateurs").param("tri", "role").param("sens", "desc").with(admin()))
                .andExpect(jsonPath("$.contenu[0].role").value("ETUDIANT"))
                .andExpect(jsonPath("$.contenu[0].email").value("zara.abakar@insta.example"));
        // Sans tri : le nom, comme avant.
        mockMvc.perform(get("/api/admin/utilisateurs").with(admin()))
                .andExpect(jsonPath("$.contenu[*].nom", contains("Abakar", "Abakar", "Admin", "Youssouf")));
    }

    @Test
    void refuseUnTriOuUnSensHorsDeLaListe() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs").param("tri", "motDePasse").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Tri inconnu : « motDePasse ». Colonnes possibles : nom, email, role, statut."));
        mockMvc.perform(get("/api/admin/utilisateurs").param("tri", "nom; drop table utilisateur").with(admin()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/utilisateurs").param("sens", "haut").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Sens de tri inconnu : « haut ». Valeurs possibles : asc, desc."));
    }

    @Test
    void unEtudiantNAccedePasALaGestionDesComptes() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ETUDIANT"))))
                .andExpect(status().isForbidden());
    }

    // ---------- Outils ----------

    private RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject(adminId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"));
    }

    private ResultActions envoyer(MockHttpServletRequestBuilder requete, String corps) throws Exception {
        return mockMvc.perform(requete.with(admin()).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private Long creer(String corps) throws Exception {
        String reponse = envoyer(post("/api/admin/utilisateurs"), corps)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private String etudiant(String nom, String email, String matricule) {
        return "{\"nom\":\"" + nom + "\",\"prenom\":\"P\",\"email\":\"" + email
                + "\",\"role\":\"ETUDIANT\",\"matricule\":\"" + matricule + "\",\"filiereId\":" + filiereId + "}";
    }

    private String enseignant(String nom, String email, String role) {
        return "{\"nom\":\"" + nom + "\",\"prenom\":\"P\",\"email\":\"" + email + "\",\"role\":\"" + role
                + "\",\"grade\":\"Maître-assistant\",\"departementId\":" + departementId + "}";
    }
}
