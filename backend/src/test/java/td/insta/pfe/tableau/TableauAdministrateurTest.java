package td.insta.pfe.tableau;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.Format;
import td.insta.pfe.livrable.Livrable;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.livrable.StatutRelecture;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reunion.Reunion;
import td.insta.pfe.reunion.ReunionRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-37 : l'administrateur voit les comptes actifs par rôle avec leurs connexions récentes, les
 * étudiants par filière, les enseignants et responsables par département, et l'activité de la
 * semaine ; chaque connexion réussie est notée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TableauAdministrateurTest {

    private static final String URL = "/api/tableau-de-bord/administrateur";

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
    private ProfilEnseignantRepository profilsEnseignants;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private JalonRepository jalons;

    @Autowired
    private LivrableRepository livrables;

    @Autowired
    private ReunionRepository reunions;

    @Autowired
    private PasswordEncoder encodeur;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entites;

    private Utilisateur admin;
    private Departement gi;
    private Filiere rt;
    private Filiere gl;

    @BeforeEach
    void preparer() {
        admin = utilisateurs.save(new Utilisateur("Idriss", "Saleh", "s.idriss@insta.example", "x",
                Role.ADMINISTRATEUR));
        gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
    }

    @Test
    void comptesConnexionsRepartitionEtActivite() throws Exception {
        Filiere ancienne = filieres.save(new Filiere("ANC", "Ancienne filière", Niveau.LICENCE, gi, null));
        Departement btp = departements.save(new Departement("BTP", "Bâtiment"));
        Departement hyd = departements.save(new Departement("HYD", "Hydraulique"));
        Utilisateur ali = etudiant("Haggar", "Ali", "RT-001", rt);
        Utilisateur fatime = etudiant("Ahmat", "Fatimé", "RT-002", rt);
        Utilisateur hassane = etudiant("Youssouf", "Hassane", "GL-001", gl);
        etudiant("Hassan", "Saleh", "RT-003", rt).desactiver();
        Utilisateur hawa = enseignant("Ahmat", "Hawa", Role.ENSEIGNANT, gi);
        enseignant("Mahamat", "Moussa", Role.ENSEIGNANT, hyd);
        Utilisateur brahim = enseignant("Oumar", "Brahim", Role.RESPONSABLE, gi);
        utilisateurs.save(new Utilisateur("Adoum", "Khalil", "k.adoum@exemple.td", "x", Role.ENCADRANT_EXTERNE));

        // Activité : un sujet soumis cette semaine, un autre il y a dix jours ; un dépôt relu et une
        // réunion cette semaine, un dépôt plus ancien.
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                Fuseau.aujourdhui().plusDays(200)));
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow();
        Sujet recent = sujet(hawa, annee, "Supervision d'un réseau");
        Sujet ancien = sujet(hawa, annee, "Annuaire du campus");
        Projet projet = projets.save(new Projet(groupes.save(new Groupe(annee, rt, ali)), recent));
        Jalon cahier = jalons.save(new Jalon(rt, annee, "Cahier des charges", Fuseau.aujourdhui().plusDays(5),
                brahim));
        Livrable v1 = livrables.save(new Livrable(projet, cahier, 1, "cdc-v1.pdf", Format.PDF, 1024,
                "livrables/" + UUID.randomUUID(), ali));
        Livrable v2 = new Livrable(projet, cahier, 2, "cdc-v2.pdf", Format.PDF, 1024,
                "livrables/" + UUID.randomUUID(), ali);
        v2.relire(StatutRelecture.VALIDE, null, hawa);
        livrables.save(v2);
        reunions.save(new Reunion(projet, Fuseau.aujourdhui(), "Lancement du projet.", hawa));
        entites.flush();
        jdbc.update("update filiere set actif = false where id = ?", ancienne.getId());
        jdbc.update("update departement set actif = false where id in (?, ?)", btp.getId(), hyd.getId());
        ilYA("update sujet set date_soumission = ? where id = ?", 10, ancien.getId());
        ilYA("update livrable set depose_le = ? where id = ?", 9, v1.getId());
        // Comptes : seuls Ali et Fatimé sont nouveaux cette semaine.
        jdbc.update("update utilisateur set date_creation = ?",
                Timestamp.from(Instant.now().minusSeconds(20 * 86_400L)));
        jdbc.update("update utilisateur set date_creation = ? where id in (?, ?)", Timestamp.from(Instant.now()),
                ali.getId(), fatime.getId());
        // Connexions : Ali il y a trois jours, Hassane il y a quarante, Hawa hier, l'administrateur maintenant.
        ilYA("update utilisateur set derniere_connexion = ? where id = ?", 3, ali.getId());
        ilYA("update utilisateur set derniere_connexion = ? where id = ?", 40, hassane.getId());
        ilYA("update utilisateur set derniere_connexion = ? where id = ?", 1, hawa.getId());
        ilYA("update utilisateur set derniere_connexion = ? where id = ?", 0, admin.getId());
        entites.clear();

        mockMvc.perform(get(URL).with(role(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comptesActifs").value(8))
                .andExpect(jsonPath("$.joursConnexion").value(30))
                .andExpect(jsonPath("$.roles[*].role",
                        contains("ETUDIANT", "ENSEIGNANT", "RESPONSABLE", "ADMINISTRATEUR", "ENCADRANT_EXTERNE")))
                .andExpect(jsonPath("$.roles[*].actifs", contains(3, 2, 1, 1, 1)))
                .andExpect(jsonPath("$.roles[*].desactives", contains(1, 0, 0, 0, 0)))
                // Hassane, connecté il y a quarante jours, n'est ni récent ni « jamais connecté ».
                .andExpect(jsonPath("$.roles[*].connectesRecemment", contains(1, 1, 0, 1, 0)))
                .andExpect(jsonPath("$.roles[*].jamaisConnectes", contains(1, 1, 1, 0, 1)))
                // BTP, désactivé et vide, disparaît ; Hydraulique, désactivé, garde un enseignant actif.
                .andExpect(jsonPath("$.departements[*].code", contains("GI", "HYD")))
                .andExpect(jsonPath("$.departements[*].actif", contains(true, false)))
                .andExpect(jsonPath("$.departements[*].enseignants", contains(1, 1)))
                .andExpect(jsonPath("$.departements[*].responsables", contains(1, 0)))
                .andExpect(jsonPath("$.departements[0].filieres[*].code", contains("GL", "RT")))
                .andExpect(jsonPath("$.departements[0].filieres[*].etudiants", contains(1, 2)))
                .andExpect(jsonPath("$.departements[0].filieres[*].connectesRecemment", contains(0, 1)))
                .andExpect(jsonPath("$.departements[0].filieres[*].jamaisConnectes", contains(0, 1)))
                .andExpect(jsonPath("$.departements[1].filieres", hasSize(0)))
                .andExpect(jsonPath("$.joursActivite").value(7))
                .andExpect(jsonPath("$.activite.sujetsSoumis").value(1))
                .andExpect(jsonPath("$.activite.livrablesDeposes").value(1))
                .andExpect(jsonPath("$.activite.relectures").value(1))
                .andExpect(jsonPath("$.activite.reunions").value(1))
                .andExpect(jsonPath("$.activite.nouveauxComptes").value(2));
    }

    @Test
    void uneConnexionReussieEstNotee() throws Exception {
        Utilisateur ali = utilisateurs.save(new Utilisateur("Haggar", "Ali", "a.haggar@insta.example",
                encodeur.encode("MotDePasse-2026"), Role.ETUDIANT));
        assertThat(ali.getDerniereConnexion()).isNull();
        Instant avant = Instant.now();
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a.haggar@insta.example\",\"motDePasse\":\"faux\"}"))
                .andExpect(status().isUnauthorized());
        entites.flush();
        entites.clear();
        assertThat(utilisateurs.findById(ali.getId()).orElseThrow().getDerniereConnexion()).isNull();

        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a.haggar@insta.example\",\"motDePasse\":\"MotDePasse-2026\"}"))
                .andExpect(status().isOk());
        entites.flush();
        entites.clear();
        assertThat(utilisateurs.findById(ali.getId()).orElseThrow().getDerniereConnexion()).isAfterOrEqualTo(avant);
    }

    @Test
    void reserveALAdministrateur() throws Exception {
        Utilisateur ali = etudiant("Haggar", "Ali", "RT-001", rt);
        Utilisateur hawa = enseignant("Ahmat", "Hawa", Role.ENSEIGNANT, gi);
        Utilisateur brahim = enseignant("Oumar", "Brahim", Role.RESPONSABLE, gi);
        for (Utilisateur u : List.of(ali, hawa, brahim)) {
            mockMvc.perform(get(URL).with(role(u))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    private void ilYA(String sql, int jours, Long id) {
        jdbc.update(sql, Timestamp.from(Instant.now().minusSeconds(jours * 86_400L)), id);
    }

    private Sujet sujet(Utilisateur auteur, AnneeUniversitaire annee, String titre) {
        Sujet s = new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 1, List.of(rt), List.of("Linux")));
        s.soumettre();
        return sujets.save(s);
    }

    private Utilisateur enseignant(String nom, String prenom, Role role, Departement departement) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
        profilsEnseignants.save(new ProfilEnseignant(u, "Docteur", departement, 4));
        return u;
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule, Filiere filiere) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, filiere));
        return u;
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
