package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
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

/** US-17 : catalogue des sujets validés, filtrable ; un étudiant n'y voit que sa filière. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CatalogueTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private ProfilEtudiantRepository profils;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private Utilisateur ousmane;
    private Utilisateur zara;
    private Utilisateur responsable;
    private Filiere gl;
    private Filiere rt;
    private Long etudiantGl;
    private Long etudiantRt;
    private Long enseignant;
    private Long stocks;
    private Long solaire;
    private Long reseau;
    private Long brouillon;
    private Long soumis;

    @BeforeEach
    void preparer() {
        ousmane = personne("Ousmane", "Brahim", "o.brahim@insta.td", Role.ENSEIGNANT);
        zara = personne("Mahamat", "Zara", "z.mahamat@insta.td", Role.ENSEIGNANT);
        responsable = personne("Idriss", "Ali", "a.idriss@insta.td", Role.RESPONSABLE);
        enseignant = zara.getId();
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, responsable));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        etudiantGl = etudiant("Abakar", "Annadif", "a.annadif@insta.td", "GL-2025-001", gl);
        etudiantRt = etudiant("Hassan", "Fatimé", "f.hassan@insta.td", "RT-2025-001", rt);
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow();

        stocks = valide(annee, ousmane, "Suivi des stocks de la pharmacie", "Génie logiciel",
                "Gérer les entrées et sorties de médicaments.", List.of(gl), List.of("Angular", "Spring Boot"));
        solaire = valide(annee, zara, "Supervision d'une centrale solaire", "Énergie solaire",
                "Tableau de bord de production photovoltaïque.", List.of(gl, rt), List.of("Python", "angular"));
        reseau = valide(annee, ousmane, "Audit du réseau du campus", "Réseaux",
                "Cartographier et sécuriser le réseau.", List.of(rt), List.of("Cisco"));
        brouillon = sujets.save(new Sujet(zara, annee, contenu("Brouillon caché", "Génie logiciel", "x",
                List.of(gl), List.of()))).getId();
        Sujet enAttente = new Sujet(zara, annee, contenu("Sujet en attente", "Génie logiciel", "x", List.of(gl),
                List.of()));
        enAttente.soumettre();
        soumis = sujets.save(enAttente).getId();
    }

    @Test
    void lEtudiantNeVoitQueLesSujetsValidesDeSaFiliere() throws Exception {
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ETUDIANT", etudiantGl)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value("2025-2026"))
                .andExpect(jsonPath("$.filiereImposee.code").value("GL"))
                .andExpect(jsonPath("$.totalVisible").value(2))
                .andExpect(jsonPath("$.sujets[*].titre",
                        contains("Suivi des stocks de la pharmacie", "Supervision d'une centrale solaire")))
                .andExpect(jsonPath("$.sujets[0].encadrant.nom").value("Ousmane"))
                .andExpect(jsonPath("$.sujets[0].technologies", contains("Angular", "Spring Boot")))
                .andExpect(jsonPath("$.facettes.filieres", empty()));

        // Demander une autre filière ne change rien : la filière de l'étudiant s'impose.
        mockMvc.perform(get("/api/sujets/catalogue").param("filiere", rt.getId().toString())
                .with(role("ETUDIANT", etudiantGl)))
                .andExpect(jsonPath("$.sujets[*].titre",
                        contains("Suivi des stocks de la pharmacie", "Supervision d'une centrale solaire")));

        mockMvc.perform(get("/api/sujets/catalogue").with(role("ETUDIANT", etudiantRt)))
                .andExpect(jsonPath("$.sujets[*].titre",
                        contains("Audit du réseau du campus", "Supervision d'une centrale solaire")));
    }

    @Test
    void lePersonnelVoitToutesLesFilieresEtPeutFiltrerDessus() throws Exception {
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ENSEIGNANT", enseignant)))
                .andExpect(jsonPath("$.filiereImposee", nullValue()))
                .andExpect(jsonPath("$.totalVisible").value(3))
                .andExpect(jsonPath("$.facettes.filieres[*].code", contains("GL", "RT")))
                .andExpect(jsonPath("$.facettes.domaines", contains("Énergie solaire", "Génie logiciel", "Réseaux")))
                .andExpect(jsonPath("$.facettes.technologies", contains("Angular", "Cisco", "Python", "Spring Boot")))
                .andExpect(jsonPath("$.facettes.encadrants[*].nom", contains("Mahamat", "Ousmane")));

        mockMvc.perform(get("/api/sujets/catalogue").param("filiere", rt.getId().toString())
                .with(role("RESPONSABLE", responsable.getId())))
                .andExpect(jsonPath("$.sujets[*].titre",
                        contains("Audit du réseau du campus", "Supervision d'une centrale solaire")));
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ADMINISTRATEUR", responsable.getId())))
                .andExpect(status().isOk());
    }

    @Test
    void lesFiltresSeCombinentSansTenirCompteDesAccentsNiDeLaCasse() throws Exception {
        filtrer("domaine", "energie SOLAIRE").andExpect(jsonPath("$.sujets[*].id", contains(solaire.intValue())));
        filtrer("technologie", "ANGULAR").andExpect(jsonPath("$.sujets[*].id",
                contains(stocks.intValue(), solaire.intValue())));
        filtrer("encadrant", ousmane.getId().toString()).andExpect(jsonPath("$.sujets[*].id",
                contains(reseau.intValue(), stocks.intValue())));
        filtrer("texte", "  MÉDICAMENTS ").andExpect(jsonPath("$.sujets[*].id", contains(stocks.intValue())));
        filtrer("texte", "cisco").andExpect(jsonPath("$.sujets[*].id", contains(reseau.intValue())));
        filtrer("texte", "introuvable").andExpect(jsonPath("$.sujets", empty()))
                .andExpect(jsonPath("$.totalVisible").value(3));

        mockMvc.perform(get("/api/sujets/catalogue").param("technologie", "angular")
                .param("encadrant", ousmane.getId().toString()).with(role("ENSEIGNANT", enseignant)))
                .andExpect(jsonPath("$.sujets[*].id", contains(stocks.intValue())));
    }

    @Test
    void sansAnneeActiveLeCatalogueEstVide() throws Exception {
        em.flush();
        jdbc.update("update annee_universitaire set active = null");
        em.clear();
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ETUDIANT", etudiantGl)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee", nullValue()))
                .andExpect(jsonPath("$.filiereImposee.code").value("GL"))
                .andExpect(jsonPath("$.sujets", empty()));
    }

    @Test
    void laFicheDUnSujetValideSOuvreDepuisLeCatalogue() throws Exception {
        mockMvc.perform(get("/api/sujets/" + stocks).with(role("ETUDIANT", etudiantGl)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Suivi des stocks de la pharmacie"))
                .andExpect(jsonPath("$.modifiable").value(false))
                .andExpect(jsonPath("$.decidable").value(false));
        mockMvc.perform(get("/api/sujets/" + stocks).with(role("ETUDIANT", etudiantRt)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sujets/" + stocks).with(role("ENSEIGNANT", enseignant)))
                .andExpect(status().isOk());

        // Ni brouillon ni sujet en attente ne sortent du cercle de leur auteur et du responsable.
        mockMvc.perform(get("/api/sujets/" + brouillon).with(role("ETUDIANT", etudiantGl)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sujets/" + soumis).with(role("ETUDIANT", etudiantGl)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/sujets/" + soumis).with(role("ENSEIGNANT", ousmane.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void lesAutresNOntPasAccesAuCatalogue() throws Exception {
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ENCADRANT_EXTERNE", enseignant)))
                .andExpect(status().isForbidden());
        Long sansProfil = personne("Kaltouma", "Ali", "k.ali@insta.td", Role.ETUDIANT).getId();
        mockMvc.perform(get("/api/sujets/catalogue").with(role("ETUDIANT", sansProfil)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Votre compte n'est rattaché à aucune filière : contactez la scolarité."));
        mockMvc.perform(get("/api/sujets/" + stocks).with(role("ETUDIANT", sansProfil)))
                .andExpect(status().isNotFound());
    }

    @Test
    void lApercuCoupeLaDescriptionALaFinDUnMot() {
        String longue = "mot ".repeat(100).strip();
        String apercu = SujetDtos.SujetCatalogue.apercu(longue);
        assertThat(apercu).endsWith("mot …").hasSizeLessThanOrEqualTo(SujetDtos.SujetCatalogue.LONGUEUR_APERCU + 2);
        assertThat(SujetDtos.SujetCatalogue.apercu("Court.")).isEqualTo("Court.");
        assertThat(CatalogueService.normaliser("  Énergie   SOLAIRE ")).isEqualTo("energie solaire");
        assertThat(CatalogueService.normaliser(null)).isEmpty();
    }

    // ---------- Outils ----------

    private org.springframework.test.web.servlet.ResultActions filtrer(String filtre, String valeur)
            throws Exception {
        return mockMvc.perform(get("/api/sujets/catalogue").param(filtre, valeur)
                .with(role("ENSEIGNANT", enseignant)));
    }

    private Long valide(AnneeUniversitaire annee, Utilisateur auteur, String titre, String domaine,
            String description, List<Filiere> visees, List<String> technologies) {
        Sujet s = new Sujet(auteur, annee, contenu(titre, domaine, description, visees, technologies));
        s.soumettre();
        s.valider(responsable);
        return sujets.save(s).getId();
    }

    private static Sujet.Contenu contenu(String titre, String domaine, String description, List<Filiere> visees,
            List<String> technologies) {
        return new Sujet.Contenu(titre, description, "Des objectifs", null, domaine, 1, visees, technologies);
    }

    private Utilisateur personne(String nom, String prenom, String email, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom, email, "x", role));
    }

    private Long etudiant(String nom, String prenom, String email, String matricule, Filiere f) {
        Utilisateur u = personne(nom, prenom, email, Role.ETUDIANT);
        profils.save(new ProfilEtudiant(u, matricule, f));
        return u.getId();
    }

    private static RequestPostProcessor role(String role, Long id) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
