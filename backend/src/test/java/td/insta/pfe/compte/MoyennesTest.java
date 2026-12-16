package td.insta.pfe.compte;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** US-23 : le responsable saisit ou importe les moyennes des étudiants de sa filière. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MoyennesTest {

    private static final String ENTETE = "Matricule;Nom;Moyenne générale\n";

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
    private MoyenneEtudiantRepository moyennes;

    @Autowired
    private AnneeService anneeService;

    private Utilisateur responsable;
    private Filiere gl;
    private Filiere rt;
    private Utilisateur fatime;
    private Utilisateur brahim;
    private Utilisateur hors;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, responsable));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null));
        fatime = etudiant("Haroun", "Fatimé", "GL-001", gl);
        brahim = etudiant("Abakar", "Brahim", "GL-002", gl);
        hors = etudiant("Saleh", "Ali", "RT-001", rt);
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 9, 1), LocalDate.of(2026, 7, 31)));
    }

    @Test
    void leResponsableSaisitEtEffaceUneMoyenne() throws Exception {
        mockMvc.perform(get("/api/moyennes/" + gl.getId()).with(role("RESPONSABLE", responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value("2025-2026"))
                .andExpect(jsonPath("$.code").value("GL"))
                .andExpect(jsonPath("$.etudiants[*].nom", contains("Abakar", "Haroun")))
                .andExpect(jsonPath("$.etudiants[0].moyenne", nullValue()));

        saisir(brahim, "13.5").andExpect(status().isOk())
                .andExpect(jsonPath("$.moyenne").value(13.5))
                .andExpect(jsonPath("$.saisiePar").value("Brahim Oumar"));
        saisir(brahim, "14.25").andExpect(jsonPath("$.moyenne").value(14.25));
        assertThat(moyennes.findAll()).singleElement()
                .satisfies(m -> assertThat(m.getMoyenne()).isEqualByComparingTo("14.25"));

        for (String faux : new String[] {"20.01", "-1", "12.345"}) {
            saisir(brahim, faux).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(
                            "La moyenne doit être comprise entre 0 et 20, avec deux décimales au plus."));
        }
        saisir(brahim, "null").andExpect(status().isOk()).andExpect(jsonPath("$.moyenne", nullValue()));
        assertThat(moyennes.findAll()).isEmpty();
    }

    @Test
    void leResponsableNeVoitQueSesFilieres() throws Exception {
        saisir(hors, "12").andExpect(status().isNotFound());
        mockMvc.perform(get("/api/moyennes/" + rt.getId()).with(role("RESPONSABLE", responsable)))
                .andExpect(status().isNotFound());
        Utilisateur admin = utilisateurs.save(new Utilisateur("Admin", "Insta", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        mockMvc.perform(put("/api/moyennes/" + rt.getId() + "/" + hors.getId()).with(role("ADMINISTRATEUR", admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"moyenne\":12}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/moyennes/" + gl.getId()).with(role("ETUDIANT", fatime)))
                .andExpect(status().isForbidden());
    }

    @Test
    void lImportEstToutOuRien() throws Exception {
        moyennes.save(new MoyenneEtudiant(fatime.getId(), anneeId(), new BigDecimal("10"), responsable));
        String contenu = ENTETE + "gl-001;Haroun;15,75\nGL-002;Abakar;12\n";

        importer(contenu, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(2))
                .andExpect(jsonPath("$.importe").value(false))
                .andExpect(jsonPath("$.moyennes[0].etudiant").value("Fatimé Haroun"))
                .andExpect(jsonPath("$.moyennes[0].moyenne").value(15.75))
                .andExpect(jsonPath("$.moyennes[0].ancienne").value(10.0))
                .andExpect(jsonPath("$.moyennes[1].ancienne", nullValue()));
        assertThat(moyennes.findAll()).hasSize(1);

        importer(ENTETE + "GL-001;Haroun;21\nRT-001;Saleh;12\nGL-002;;\nGL-002;Abakar;abc\n", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importe").value(false))
                .andExpect(jsonPath("$.erreurs[0].messages[0]").value(
                        "Moyenne invalide : « 21 » (un nombre entre 0 et 20, deux décimales au plus)."))
                .andExpect(jsonPath("$.erreurs[1].messages[0]").value(
                        "Aucun étudiant de GL n'a le matricule RT-001."))
                .andExpect(jsonPath("$.erreurs[2].messages[0]").value("Moyenne manquante."))
                .andExpect(jsonPath("$.erreurs[3].messages", contains(
                        "Matricule GL-002 déjà présent à la ligne 4.",
                        "Moyenne invalide : « abc » (un nombre entre 0 et 20, deux décimales au plus).")));
        assertThat(moyennes.findAll()).hasSize(1);

        importer(contenu, false).andExpect(status().isOk()).andExpect(jsonPath("$.importe").value(true));
        assertThat(moyennes.findAll()).extracting(MoyenneEtudiant::getMoyenne)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactlyInAnyOrder(new BigDecimal("15.75"), new BigDecimal("12"));

        importer("Matricule;Note\nGL-001;12\n", true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Colonne introuvable : moyenne. La première ligne doit "
                        + "contenir les intitulés : matricule ; moyenne."));
        importer(ENTETE, true).andExpect(status().isBadRequest());
        importer("", true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le fichier est vide."));
    }

    @Test
    void lesMoyennesSontLuesAuFormatFrancaisOuAnglais() {
        assertThat(MoyennesService.lireMoyenne("12,5")).isEqualByComparingTo("12.5");
        assertThat(MoyennesService.lireMoyenne(" 20 ")).isEqualByComparingTo("20");
        assertThat(MoyennesService.lireMoyenne("0.05")).isEqualByComparingTo("0.05");
        for (String faux : new String[] {"", "1e1", "12,", ".5", "1.2.3", "-3", "20,5", "9,999"}) {
            assertThat(MoyennesService.lireMoyenne(faux)).as(faux).isNull();
        }
    }

    // ---------- Outils ----------

    private Long anneeId() {
        return anneeService.lister().getFirst().id();
    }

    private ResultActions saisir(Utilisateur etudiant, String moyenne) throws Exception {
        Filiere f = etudiant == hors ? rt : gl;
        return mockMvc.perform(put("/api/moyennes/" + f.getId() + "/" + etudiant.getId())
                .with(role("RESPONSABLE", responsable))
                .contentType(MediaType.APPLICATION_JSON).content("{\"moyenne\":" + moyenne + "}"));
    }

    private ResultActions importer(String contenu, boolean simulation) throws Exception {
        return mockMvc.perform(multipart("/api/moyennes/" + gl.getId() + "/import")
                .file(new MockMultipartFile("fichier", "moyennes.csv", "text/csv",
                        contenu.getBytes(StandardCharsets.UTF_8)))
                .param("simulation", String.valueOf(simulation))
                .with(role("RESPONSABLE", responsable)));
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule, Filiere filiere) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, filiere));
        return u;
    }

    private static RequestPostProcessor role(String role, Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
