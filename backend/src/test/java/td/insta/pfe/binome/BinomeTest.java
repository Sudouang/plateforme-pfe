package td.insta.pfe.binome;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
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
 * US-20 : un étudiant invite un camarade de sa filière à former un binôme. Une seule invitation
 * en attente à la fois ; l'invité est prévenu par e-mail et voit l'invitation sur sa page.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class BinomeTest {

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

    @Autowired
    private JdbcTemplate jdbc;

    private Filiere gl;
    private Filiere rt;
    private Utilisateur fatime;
    private Utilisateur brahim;
    private Utilisateur zara;

    @BeforeEach
    void preparer() {
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null));
        fatime = etudiant("Haroun", "Fatimé", "GL-001", gl);
        brahim = etudiant("Abakar", "Brahim", "GL-002", gl);
        zara = etudiant("Mahamat", "Zara", "GL-003", gl);
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
    }

    @Test
    void lEtudiantInviteUnCamaradeQuiEnEstPrevenu() throws Exception {
        mockMvc.perform(get("/api/binome").with(en(fatime)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value("2025-2026"))
                .andExpect(jsonPath("$.filiere").value("GL"))
                .andExpect(jsonPath("$.membres[*].prenom", contains("Fatimé")))
                .andExpect(jsonPath("$.complet").value(false))
                .andExpect(jsonPath("$.invitationEnvoyee", nullValue()));

        inviter(fatime, brahim)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitationEnvoyee.etudiant.prenom").value("Brahim"))
                .andExpect(jsonPath("$.membres[*].prenom", contains("Fatimé")));
        assertThat(evenements.stream(InvitationEnvoyee.class)).singleElement().satisfies(e -> {
            assertThat(e.email()).isEqualTo(brahim.getEmail());
            assertThat(e.prenomInvite()).isEqualTo("Brahim");
            assertThat(e.auteur()).isEqualTo("Fatimé Haroun");
        });

        mockMvc.perform(get("/api/binome").with(en(brahim)))
                .andExpect(jsonPath("$.invitationsRecues[0].etudiant.prenom").value("Fatimé"))
                .andExpect(jsonPath("$.invitationsRecues[0].dateEnvoi").exists());
    }

    @Test
    void uneSeuleInvitationEnAttenteALaFois() throws Exception {
        inviter(fatime, brahim).andExpect(status().isOk());
        inviter(fatime, zara)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Vous avez déjà invité Brahim Abakar : annulez cette invitation avant d'en envoyer une autre."));

        mockMvc.perform(delete("/api/binome/invitation").with(en(fatime)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitationEnvoyee", nullValue()));
        mockMvc.perform(get("/api/binome").with(en(brahim)))
                .andExpect(jsonPath("$.invitationsRecues", empty()));
        mockMvc.perform(delete("/api/binome/invitation").with(en(fatime)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Vous n'avez aucune invitation en attente."));

        inviter(fatime, zara)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitationEnvoyee.etudiant.prenom").value("Zara"));
        assertThat(groupes.findAll()).hasSize(1);
    }

    @Test
    void lInvitationResteDansLaMemeFiliere() throws Exception {
        Utilisateur ali = etudiant("Haggar", "Ali", "RT-001", rt);
        inviter(fatime, ali)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Vous ne pouvez inviter qu'un étudiant de votre filière (GL)."));
        inviter(fatime, fatime)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Vous ne pouvez pas vous inviter vous-même."));

        Utilisateur enseignant = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.td", "x",
                Role.ENSEIGNANT));
        mockMvc.perform(post("/api/binome/invitation").with(en(fatime)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"etudiantId\":" + enseignant.getId() + "}"))
                .andExpect(status().isNotFound());
        zara.desactiver();
        inviter(fatime, zara).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/binome/invitation").with(en(fatime)).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        assertThat(invitations.findAll()).isEmpty();
    }

    @Test
    void unBinomeCompletNeSeRecomposePas() throws Exception {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow();
        Groupe complet = new Groupe(annee, gl, brahim);
        complet.accueillir(zara);
        groupes.save(complet);

        inviter(fatime, zara)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Zara Mahamat a déjà un binôme."));
        inviter(brahim, fatime)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Vous avez déjà un binôme."));
        mockMvc.perform(get("/api/binome").with(en(zara)))
                .andExpect(jsonPath("$.complet").value(true))
                .andExpect(jsonPath("$.membres[*].prenom", contains("Brahim", "Zara")));
        assertThatThrownBy(() -> complet.accueillir(fatime)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lesCamaradesProposesSontCeuxDeLaFiliereSansBinome() throws Exception {
        etudiant("Haggar", "Ali", "RT-001", rt);
        Utilisateur aicha = etudiant("Moussa", "Aïcha", "GL-004", gl);
        aicha.desactiver();
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow();
        Groupe complet = new Groupe(annee, gl, brahim);
        complet.accueillir(etudiant("Idriss", "Hassan", "GL-005", gl));
        groupes.save(complet);

        mockMvc.perform(get("/api/binome/camarades").with(en(fatime)))
                .andExpect(jsonPath("$[*].prenom", contains("Zara")))
                .andExpect(jsonPath("$[0].matricule").value("GL-003"));
        Utilisateur yacoub = etudiant("Ali", "Yacoub", "GL-006", gl);
        mockMvc.perform(get("/api/binome/camarades").with(en(fatime)))
                .andExpect(jsonPath("$[*].prenom", contains("Yacoub", "Zara")));
        mockMvc.perform(get("/api/binome/camarades").param("texte", "ZARA mahamat").with(en(fatime)))
                .andExpect(jsonPath("$[*].prenom", contains("Zara")));
        mockMvc.perform(get("/api/binome/camarades").param("texte", "gl-006").with(en(fatime)))
                .andExpect(jsonPath("$[*].id", contains(yacoub.getId().intValue())));
        mockMvc.perform(get("/api/binome/camarades").param("texte", "fatime").with(en(zara)))
                .andExpect(jsonPath("$[*].prenom", contains("Fatimé")));
    }

    @Test
    void reserveAuxEtudiantsAvecUneFiliereEtUneAnneeActive() throws Exception {
        mockMvc.perform(get("/api/binome").with(role("ENSEIGNANT", 1L))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/binome/camarades").with(role("RESPONSABLE", 1L))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/binome")).andExpect(status().isUnauthorized());

        Utilisateur sansProfil = utilisateurs.save(new Utilisateur("Saleh", "Moussa", "m.saleh@insta.td", "x",
                Role.ETUDIANT));
        mockMvc.perform(get("/api/binome").with(en(sansProfil)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Votre compte n'est rattaché à aucune filière : contactez l'administrateur."));

        jdbc.update("update annee_universitaire set active = null");
        mockMvc.perform(get("/api/binome").with(en(fatime)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Aucune année universitaire n'est active : les binômes ne peuvent pas encore être formés."));
    }

    @Test
    void laBaseRefuseDeuxInvitationsEnAttentePourLeMemeGroupe() {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow();
        Groupe groupe = groupes.save(new Groupe(annee, gl, fatime));
        invitations.saveAndFlush(new Invitation(groupe, brahim));
        assertThatThrownBy(() -> invitations.saveAndFlush(new Invitation(groupe, zara)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------- Outils ----------

    private Utilisateur etudiant(String nom, String prenom, String matricule, Filiere filiere) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, filiere));
        return u;
    }

    private ResultActions inviter(Utilisateur auteur, Utilisateur invite) throws Exception {
        return mockMvc.perform(post("/api/binome/invitation").with(en(auteur))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + invite.getId() + "}"));
    }

    private static RequestPostProcessor en(Utilisateur etudiant) {
        return role("ETUDIANT", etudiant.getId());
    }

    private static RequestPostProcessor role(String role, Long id) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
