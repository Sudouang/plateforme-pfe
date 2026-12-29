package td.insta.pfe.annee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** US-54 : contrôle puis archivage définitif d'une année terminée et non active, par l'administrateur seul. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ArchivageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    private Utilisateur admin;
    private Utilisateur encadrant;
    private Filiere rt;
    private AnneeUniversitaire passee;

    @BeforeEach
    void preparer() {
        admin = garder(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x", Role.ADMINISTRATEUR));
        encadrant = garder(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null));
        int depart = Fuseau.aujourdhui().getYear() - 3;
        passee = garder(new AnneeUniversitaire(depart + "-" + (depart + 1), LocalDate.of(depart, 10, 1),
                LocalDate.of(depart + 1, 7, 31)));
        em.flush();
    }

    @Test
    void uneAnneeTermineeSArchiveDefinitivement() throws Exception {
        controle(passee).andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(passee.getLibelle()))
                .andExpect(jsonPath("$.conditions", empty()))
                .andExpect(jsonPath("$.blocages", empty()))
                .andExpect(jsonPath("$.avertissements", empty()));

        archiver(passee, passee.getLibelle(), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.archiveeLe").isNotEmpty());
        assertThat(jdbc.queryForObject("select archivee_par_id from annee_universitaire where id = ?", Long.class,
                passee.getId())).isEqualTo(admin.getId());
        mockMvc.perform(get("/api/admin/annees").with(en(admin)))
                .andExpect(jsonPath("$[0].archiveeLe").isNotEmpty());

        // Rien ne permet d'y revenir : ni un second archivage, ni une activation, ni une modification.
        controle(passee).andExpect(status().isConflict());
        archiver(passee, passee.getLibelle(), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'année " + passee.getLibelle() + " est déjà archivée."));
        mockMvc.perform(post("/api/admin/annees/" + passee.getId() + "/activation").with(en(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'année " + passee.getLibelle() + AnneesArchivees.REFUS));
        mockMvc.perform(put("/api/admin/annees/" + passee.getId()).with(en(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"libelle\":\"" + passee.getLibelle()
                        + "\",\"dateDebut\":\"" + passee.getDateDebut().plusDays(1) + "\",\"dateFin\":\""
                        + passee.getDateFin() + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void leLibelleDoitEtreRecopie() throws Exception {
        archiver(passee, "2001-2002", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString(passee.getLibelle())));
        archiver(passee, " ", "").andExpect(status().isBadRequest());
        assertThat(archivee()).isFalse();
    }

    @Test
    void uneAnneeActiveOuPasTermineeNeSArchivePas() throws Exception {
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        AnneeUniversitaire enCours = garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1),
                debut, debut.plusDays(300)));
        enCours.activer();
        em.flush();

        // Le contrôle se lit à tout moment, même sur l'année active.
        controle(enCours).andExpect(status().isOk())
                .andExpect(jsonPath("$.conditions", hasSize(2)))
                .andExpect(jsonPath("$.conditions[0]").value(containsString("est active")))
                .andExpect(jsonPath("$.conditions[1]").value(containsString("se termine le")));
        archiver(enCours, enCours.getLibelle(), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("est active")));
    }

    @Test
    void uneSoutenanceAVenirBloque() throws Exception {
        PlanningsEssai.avecJury(em, rt, passee, projet("Annuaire"), admin, Map.of(RoleJury.ENCADRANT, encadrant), true);
        jdbc.update("update creneau set jour = ?", Fuseau.aujourdhui().plusDays(2));
        em.clear();
        controle(passee).andExpect(jsonPath("$.blocages[*].titre", contains("1 soutenance publiée est à venir")))
                .andExpect(jsonPath("$.blocages[0].elements[0]").value(containsString("« Annuaire », le ")));
        archiver(passee, passee.getLibelle(), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("1 soutenance publiée est à venir")));
        assertThat(archivee()).isFalse();
    }

    @Test
    void lesAvertissementsSeConfirmentEtUneListeChangeeEstRefusee() throws Exception {
        projet("Annuaire");
        String ancienne = JsonPath.read(controle(passee).andExpect(jsonPath("$.blocages", empty()))
                .andExpect(jsonPath("$.avertissements[*].titre",
                        contains("1 planning de soutenances n'est pas publié")))
                .andExpect(jsonPath("$.avertissements[0].elements", contains("RT – Réseaux et télécommunications")))
                .andReturn().getResponse().getContentAsString(), "$.liste");

        sujet("Drone").soumettre();
        em.flush();
        archiver(passee, passee.getLibelle(), ancienne).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("a changé depuis votre affichage")));
        assertThat(archivee()).isFalse();

        String nouvelle = JsonPath.read(controle(passee)
                .andExpect(jsonPath("$.avertissements[?(@.titre == '1 sujet attend une décision')].elements[0]",
                        contains("« Drone »")))
                .andReturn().getResponse().getContentAsString(), "$.liste");
        archiver(passee, passee.getLibelle(), nouvelle).andExpect(status().isOk());
        assertThat(archivee()).isTrue();
    }

    @Test
    void seulLAdministrateurControleEtArchive() throws Exception {
        for (Role role : Role.values()) {
            if (role != Role.ADMINISTRATEUR) {
                RequestPostProcessor autre = jwt().jwt(j -> j.subject(encadrant.getId().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
                mockMvc.perform(get("/api/admin/annees/" + passee.getId() + "/controle").with(autre))
                        .andExpect(status().isForbidden());
                mockMvc.perform(archivage(passee.getId(), passee.getLibelle(), "").with(autre))
                        .andExpect(status().isForbidden());
            }
        }
        mockMvc.perform(archivage(passee.getId(), passee.getLibelle(), "")).andExpect(status().isUnauthorized());
        mockMvc.perform(archivage(999_999L, passee.getLibelle(), "").with(en(admin))).andExpect(status().isNotFound());
        assertThat(archivee()).isFalse();
    }

    private boolean archivee() {
        return jdbc.queryForObject("select count(*) from annee_universitaire where archivee_le is not null",
                Long.class) > 0;
    }

    private ResultActions controle(AnneeUniversitaire a) throws Exception {
        return mockMvc.perform(get("/api/admin/annees/" + a.getId() + "/controle").with(en(admin)));
    }

    private ResultActions archiver(AnneeUniversitaire a, String libelle, String liste) throws Exception {
        return mockMvc.perform(archivage(a.getId(), libelle, liste).with(en(admin)));
    }

    private static MockHttpServletRequestBuilder archivage(Long id,
            String libelle, String liste) {
        return post("/api/admin/annees/" + id + "/archivage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"libelle\":\"" + libelle + "\",\"liste\":\"" + liste + "\"}");
    }

    private static RequestPostProcessor en(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole()));
    }

    private Sujet sujet(String titre) {
        return garder(new Sujet(encadrant, passee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux"))));
    }

    private Projet projet(String titre) {
        Utilisateur etudiant = garder(new Utilisateur("Ahmat", titre, titre.toLowerCase() + "@insta.example", "x",
                Role.ETUDIANT));
        Projet p = garder(new Projet(garder(new Groupe(passee, rt, etudiant)), sujet(titre)));
        em.flush();
        return p;
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
