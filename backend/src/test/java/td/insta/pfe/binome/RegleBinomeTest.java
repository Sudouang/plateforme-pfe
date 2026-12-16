package td.insta.pfe.binome;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.RegleBinomeService.InvitationAnnulee;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-20 : certaines années, un département veut que ses étudiants réalisent leur PFE seuls. Le
 * responsable de la filière (ou l'administrateur) interdit alors les binômes : les invitations en
 * attente sont annulées et leurs auteurs prévenus, les binômes déjà formés sont conservés.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class RegleBinomeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private ProfilEtudiantRepository profils;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private InvitationRepository invitations;

    @Autowired
    private ApplicationEvents evenements;

    private Utilisateur responsableRt;
    private Utilisateur admin;
    private Filiere gl;
    private Filiere rt;
    private Utilisateur ali;
    private Utilisateur fatime;
    private Utilisateur moussa;

    @BeforeEach
    void preparer() {
        responsableRt = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsableRt));
        ali = etudiant("Haggar", "Ali", "RT-001", rt);
        fatime = etudiant("Ahmat", "Fatimé", "RT-002", rt);
        moussa = etudiant("Youssouf", "Moussa", "RT-003", rt);
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
    }

    @Test
    void leResponsableVoitSesFilieresEtLAdministrateurToutes() throws Exception {
        mockMvc.perform(get("/api/regles-binome").with(role("RESPONSABLE", responsableRt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value("2025-2026"))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].binomesAutorises").value(true))
                .andExpect(jsonPath("$.filieres[0].decideur", nullValue()));
        mockMvc.perform(get("/api/regles-binome").with(role("ADMINISTRATEUR", admin)))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL", "RT")));

        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Abdel", "a.abakar@insta.example", "x",
                Role.RESPONSABLE));
        mockMvc.perform(get("/api/regles-binome").with(role("RESPONSABLE", autre)))
                .andExpect(status().isConflict());
        definir(role("RESPONSABLE", responsableRt), gl, false).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/regles-binome").with(role("ETUDIANT", ali))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/regles-binome").with(role("ENSEIGNANT", ali))).andExpect(status().isForbidden());
    }

    @Test
    void interdireAnnuleLesInvitationsEtGardeLesBinomesFormes() throws Exception {
        var annee = annees.findByActiveTrue().orElseThrow();
        Groupe forme = new Groupe(annee, rt, fatime);
        forme.accueillir(moussa);
        groupes.save(forme);
        Utilisateur hassan = etudiant("Ibrahim", "Hassan", "RT-004", rt);
        inviter(ali, hassan).andExpect(status().isOk());
        assertThat(invitations.enAttenteDeLaFiliere(rt.getId(), annee.getId())).hasSize(1);

        mockMvc.perform(get("/api/regles-binome").with(role("RESPONSABLE", responsableRt)))
                .andExpect(jsonPath("$.filieres[0].binomesFormes").value(1))
                .andExpect(jsonPath("$.filieres[0].invitationsEnAttente").value(1));

        definir(role("RESPONSABLE", responsableRt), rt, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.binomesAutorises").value(false))
                .andExpect(jsonPath("$.decideur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.dateDecision").exists())
                .andExpect(jsonPath("$.binomesFormes").value(1))
                .andExpect(jsonPath("$.invitationsEnAttente").value(0));
        assertThat(evenements.stream(InvitationAnnulee.class)).singleElement().satisfies(a -> {
            assertThat(a.email()).isEqualTo(ali.getEmail());
            assertThat(a.prenomAuteur()).isEqualTo("Ali");
            assertThat(a.invite()).isEqualTo("Hassan Ibrahim");
            assertThat(a.filiere()).isEqualTo("RT");
            assertThat(a.annee()).isEqualTo("2025-2026");
        });

        mockMvc.perform(get("/api/binome").with(role("ETUDIANT", ali)))
                .andExpect(jsonPath("$.binomesAutorises").value(false))
                .andExpect(jsonPath("$.invitationEnvoyee", nullValue()));
        mockMvc.perform(get("/api/binome").with(role("ETUDIANT", moussa)))
                .andExpect(jsonPath("$.complet").value(true));
        mockMvc.perform(get("/api/binome/camarades").with(role("ETUDIANT", ali)))
                .andExpect(jsonPath("$", empty()));
        inviter(ali, hassan)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Les binômes ne sont pas autorisés en filière RT pour "
                        + "l'année 2025-2026 : chaque étudiant réalise son PFE seul."));

        // Interdire de nouveau ne change rien ; l'administrateur peut ensuite les autoriser.
        definir(role("RESPONSABLE", responsableRt), rt, false).andExpect(status().isOk());
        definir(role("ADMINISTRATEUR", admin), rt, true)
                .andExpect(jsonPath("$.binomesAutorises").value(true))
                .andExpect(jsonPath("$.decideur", nullValue()));
        inviter(ali, hassan).andExpect(status().isOk());
    }

    @Test
    void leCatalogueDitALEtudiantSiLesBinomesSontPermis() throws Exception {
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ETUDIANT", ali)))
                .andExpect(jsonPath("$.binomesAutorises").value(true));
        definir(role("RESPONSABLE", responsableRt), rt, false);
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ETUDIANT", ali)))
                .andExpect(jsonPath("$.binomesAutorises").value(false));
        mockMvc.perform(get("/api/sujets/catalogue").with(role("RESPONSABLE", responsableRt)))
                .andExpect(jsonPath("$.binomesAutorises", nullValue()));
    }

    @Test
    void laDecisionEstObligatoire() throws Exception {
        mockMvc.perform(put("/api/regles-binome/" + rt.getId()).with(role("RESPONSABLE", responsableRt))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- Outils ----------

    private Utilisateur etudiant(String nom, String prenom, String matricule, Filiere filiere) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, filiere));
        return u;
    }

    private ResultActions inviter(Utilisateur auteur, Utilisateur invite) throws Exception {
        return mockMvc.perform(post("/api/binome/invitation").with(role("ETUDIANT", auteur))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + invite.getId() + "}"));
    }

    private ResultActions definir(RequestPostProcessor qui, Filiere filiere, boolean autorises) throws Exception {
        return mockMvc.perform(put("/api/regles-binome/" + filiere.getId()).with(qui)
                .contentType(MediaType.APPLICATION_JSON).content("{\"binomesAutorises\":" + autorises + "}"));
    }

    private static RequestPostProcessor role(String role, Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
