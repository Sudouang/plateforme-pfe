package td.insta.pfe.soutenance;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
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
 * US-75 : le responsable de la filière, ou l'administrateur, choisit les jurés autorisés de la
 * filière (H-21, choix provisoire de l'étudiant). Tant que la liste n'est pas enregistrée, les
 * enseignants du département de la filière sont proposés.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class JuresAutorisesControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private ProfilEnseignantRepository profils;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @MockitoSpyBean
    private ListeJuresRepository listes;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur moussa;
    private Utilisateur idriss;
    private Utilisateur externe;
    private Utilisateur etudiant;
    private Departement gi;
    private Filiere rt;
    private Filiere gl;
    private AnneeUniversitaire annee;
    private int etudiantsCrees;

    @BeforeEach
    void preparer() {
        gi = departements.save(new Departement("GI", "Génie informatique"));
        Departement langues = departements.save(new Departement("LG", "Langues"));
        responsable = enseignant("Oumar", "Brahim", Role.RESPONSABLE, gi);
        admin = utilisateurs.save(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        hawa = enseignant("Ahmat", "Hawa", Role.ENSEIGNANT, gi);
        ali = enseignant("Mahamat", "Ali", Role.ENSEIGNANT, gi);
        moussa = enseignant("Abakar", "Moussa", Role.ENSEIGNANT, langues);
        idriss = enseignant("Saleh", "Idriss", Role.ENSEIGNANT, null);
        externe = utilisateurs.save(new Utilisateur("Adoum", "Khalil", "k.adoum@exemple-telecom.example", "x",
                Role.ENCADRANT_EXTERNE));
        etudiant = etudiant();
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
    }

    @Test
    void sansListeLesEnseignantsDuDepartementDeLaFiliereSontProposes() throws Exception {
        Utilisateur ancien = enseignant("Zakaria", "Ancien", Role.ENSEIGNANT, gi);
        jdbc.update("update utilisateur set actif = false where id = ?", ancien.getId());
        em.clear();

        lire(responsable)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("RT"))
                .andExpect(jsonPath("$.departement").value("Génie informatique"))
                .andExpect(jsonPath("$.enregistree").value(false))
                .andExpect(jsonPath("$.dateModification").value(nullValue()))
                .andExpect(jsonPath("$.minimum").value(2))
                .andExpect(jsonPath("$.jures[*].nom",
                        contains("Hawa Ahmat", "Ali Mahamat", "Brahim Oumar", "Moussa Abakar", "Idriss Saleh")))
                .andExpect(jsonPath("$.jures[*].autorise", contains(true, true, true, false, false)))
                .andExpect(jsonPath("$.jures[*].duDepartement", contains(true, true, true, false, false)))
                .andExpect(jsonPath("$.jures[3].departement").value("Langues"))
                .andExpect(jsonPath("$.jures[4].departement").value(nullValue()))
                .andExpect(jsonPath("$.jures[*].actif", contains(true, true, true, true, true)));
    }

    @Test
    void lesEncadrantsDeLaFiliereEtLesProjetsAEncadrantExterneSontSignales() throws Exception {
        lire(responsable).andExpect(jsonPath("$.encadrantExterne").value(false))
                .andExpect(jsonPath("$.jures[?(@.encadreUnProjet == true)]", hasSize(0)));

        projet(rt, moussa, "Traduction automatique");
        projet(rt, externe, "Portail client");
        projet(gl, hawa, "Gestion de stock");

        lire(responsable).andExpect(jsonPath("$.encadrantExterne").value(true))
                .andExpect(jsonPath("$.jures[?(@.encadreUnProjet == true)].nom", contains("Moussa Abakar")))
                .andExpect(jsonPath("$.jures[?(@.nom == 'Moussa Abakar')].autorise", contains(false)));
    }

    @Test
    void leResponsablePuisLAdministrateurEnregistrentLaListe() throws Exception {
        enregistrer(responsable, rt, hawa, moussa)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enregistree").value(true))
                .andExpect(jsonPath("$.auteur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.dateModification").isNotEmpty())
                .andExpect(jsonPath("$.jures[?(@.autorise == true)].nom", contains("Hawa Ahmat", "Moussa Abakar")));

        lire(responsable).andExpect(jsonPath("$.jures[?(@.autorise == true)].nom",
                contains("Hawa Ahmat", "Moussa Abakar")));

        enregistrer(admin, gl, ali, idriss).andExpect(status().isOk())
                .andExpect(jsonPath("$.auteur").value("Fictif Admin"));
        enregistrer(admin, rt, hawa, ali).andExpect(status().isOk())
                .andExpect(jsonPath("$.auteur").value("Fictif Admin"));
    }

    @Test
    void enregistrerLaMemeListeNeChangeNiSaDateNiSonAuteur() throws Exception {
        String premiere = date(enregistrer(responsable, rt, hawa, ali));

        enregistrer(admin, rt, ali, hawa).andExpect(jsonPath("$.dateModification").value(premiere))
                .andExpect(jsonPath("$.auteur").value("Brahim Oumar"));
        enregistrer(admin, rt, ali, hawa, moussa)
                .andExpect(jsonPath("$.auteur").value("Fictif Admin"))
                .andExpect(jsonPath("$.dateModification").value(org.hamcrest.Matchers.not(premiere)));
    }

    @Test
    void uneListeTropCourteOuUnJureQuiNePeutPasSiegerEstRefusee() throws Exception {
        enregistrer(responsable, rt, hawa).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Choisissez au moins 2 jurés actifs : un président et un rapporteur."));
        enregistrer(responsable, rt, hawa, ali, etudiant).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Fictif Etudiant1 n'est pas un enseignant actif de l'INSTA : il ne peut pas être ajouté aux jurés."));
        enregistrer(responsable, rt, hawa, ali, externe).andExpect(status().isBadRequest());
        enregistrer(responsable, rt, hawa, ali, admin).andExpect(status().isBadRequest());
        envoyer(responsable, rt, "{\"jures\":[" + hawa.getId() + "," + ali.getId() + ",999999]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Un des jurés choisis est introuvable."));
        envoyer(responsable, rt, "{}").andExpect(status().isBadRequest());

        jdbc.update("update utilisateur set actif = false where id = ?", idriss.getId());
        em.clear();
        enregistrer(responsable, rt, hawa, ali, idriss).andExpect(status().isBadRequest());
        lire(responsable).andExpect(jsonPath("$.enregistree").value(false));
    }

    /**
     * Un juré devenu inactif, ou qui a changé de rôle, reste dans la liste et peut y rester ou en être
     * décoché ; seul l'ajout d'un nouveau compte qui ne peut pas siéger est refusé.
     */
    @Test
    void unJureDevenuInactifOuChangeDeRolePeutResterOuEtreDecoche() throws Exception {
        enregistrer(responsable, rt, hawa, ali, moussa, idriss).andExpect(status().isOk());
        jdbc.update("update utilisateur set actif = false where id = ?", idriss.getId());
        jdbc.update("update utilisateur set role = 'ENCADRANT_EXTERNE' where id = ?", moussa.getId());
        em.clear();

        lire(responsable)
                .andExpect(jsonPath("$.jures[?(@.nom == 'Idriss Saleh')].actif", contains(false)))
                .andExpect(jsonPath("$.jures[?(@.nom == 'Idriss Saleh')].autorise", contains(true)))
                .andExpect(jsonPath("$.jures[?(@.nom == 'Moussa Abakar')].actif", contains(false)))
                .andExpect(jsonPath("$.jures[?(@.nom == 'Moussa Abakar')].autorise", contains(true)));

        enregistrer(responsable, rt, hawa, ali, moussa, idriss).andExpect(status().isOk());
        enregistrer(responsable, rt, hawa, idriss, moussa).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Choisissez au moins 2 jurés actifs : un président et un rapporteur."));
        enregistrer(responsable, rt, hawa, ali).andExpect(status().isOk())
                .andExpect(jsonPath("$.jures[?(@.nom == 'Idriss Saleh')]", hasSize(0)));
        enregistrer(responsable, rt, hawa, ali, idriss).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Idriss Saleh n'est pas un enseignant actif de l'INSTA : il ne peut pas être ajouté aux jurés."));
        enregistrer(responsable, rt, hawa, ali, moussa).andExpect(status().isBadRequest());
    }

    /** Deux premiers enregistrements simultanés : le second reçoit un 409 lisible, pas une erreur 500. */
    @Test
    void deuxPremiersEnregistrementsSimultanesDonnentUnConflitClair() throws Exception {
        enregistrer(responsable, rt, hawa, ali).andExpect(status().isOk());
        // Le second a lu la base avant que le premier enregistre : il ne voit pas encore de liste.
        doReturn(Optional.empty()).when(listes).findByFiliereIdAndAnneeId(anyLong(), anyLong());

        enregistrer(admin, rt, hawa, moussa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La liste des jurés de RT vient d'être enregistrée par "
                        + "quelqu'un d'autre : rechargez la page pour voir son état actuel."));
    }

    @Test
    void horsDeSonPerimetreOuSansLeBonRoleLAccesEstRefuse() throws Exception {
        lire(responsable, gl).andExpect(status().isNotFound());
        enregistrer(responsable, gl, hawa, ali).andExpect(status().isNotFound());
        lire(hawa).andExpect(status().isForbidden());
        lire(etudiant).andExpect(status().isForbidden());
        lire(externe).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/plannings/filieres/" + rt.getId() + "/jures")).andExpect(status().isUnauthorized());
        lire(admin, gl).andExpect(status().isOk());
    }

    private Utilisateur enseignant(String nom, String prenom, Role role, Departement departement) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
        if (departement != null) {
            profils.save(new ProfilEnseignant(u, null, departement, 5));
        }
        return u;
    }

    private Utilisateur etudiant() {
        etudiantsCrees++;
        return utilisateurs.save(new Utilisateur("Etudiant" + etudiantsCrees, "Fictif",
                "etudiant" + etudiantsCrees + "@insta.example", "x", Role.ETUDIANT));
    }

    private Projet projet(Filiere f, Utilisateur encadrant, String titre) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(f), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, f, etudiant(), etudiant())),
                sujets.save(s)));
    }

    private ResultActions lire(Utilisateur u) throws Exception {
        return lire(u, rt);
    }

    private ResultActions lire(Utilisateur u, Filiere f) throws Exception {
        return mockMvc.perform(get("/api/plannings/filieres/" + f.getId() + "/jures").with(role(u)));
    }

    private ResultActions enregistrer(Utilisateur u, Filiere f, Utilisateur... jures) throws Exception {
        return envoyer(u, f, "{\"jures\":[" + String.join(",",
                Arrays.stream(jures).map(j -> j.getId().toString()).toList()) + "]}");
    }

    private ResultActions envoyer(Utilisateur u, Filiere f, String corps) throws Exception {
        return mockMvc.perform(put("/api/plannings/filieres/" + f.getId() + "/jures").with(role(u))
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static String date(ResultActions reponse) throws Exception {
        return JsonPath.read(reponse.andReturn().getResponse().getContentAsString(), "$.dateModification");
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
