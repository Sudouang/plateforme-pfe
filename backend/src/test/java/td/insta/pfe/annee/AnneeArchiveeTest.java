package td.insta.pfe.annee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.stockage.StockageMemoire;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-54 : ce que reçoit l'utilisateur, par l'API et avec de vraies transactions, quand son année est
 * archivée. Le refus arrive souvent à la validation : il garde pourtant le même message.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AnneeArchiveeTest {

    private static final String ANNEE = "(select id from annee_universitaire where libelle = '2087-2088')";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoSpyBean
    private AnneeUniversitaireRepository annees;

    @MockitoSpyBean
    private StockageMemoire stockage;

    private AnneeUniversitaire annee;
    private Utilisateur auteur;
    private Utilisateur responsable;
    private Utilisateur etudiant;
    private Filiere filiere;
    private Long brouillon;
    private Long soumis;
    private Long jalon;

    @BeforeEach
    void preparer() {
        transaction.executeWithoutResult(t -> {
            auteur = compte("auteur", Role.ENSEIGNANT);
            responsable = compte("responsable", Role.RESPONSABLE);
            etudiant = compte("etudiant", Role.ETUDIANT);
            Departement d = garder(new Departement("ARCH", "Département d'essai"));
            filiere = garder(new Filiere("ARCH", "Filière d'essai", Niveau.LICENCE, d, responsable));
            annee = garder(new AnneeUniversitaire("2087-2088", LocalDate.of(2087, 10, 1), LocalDate.of(2088, 7, 31)));
            brouillon = sujet("Brouillon").getId();
            Sujet s = sujet("Soumis");
            s.soumettre();
            soumis = s.getId();
            garder(new Projet(garder(new Groupe(annee, filiere, etudiant)), sujet("Annuaire")));
            jalon = garder(new Jalon(filiere, annee, "Rapport", LocalDate.of(2088, 6, 1), responsable)).getId();
        });
        jdbc.update("update annee_universitaire set archivee_le = current_timestamp, archivee_par_id = ? where id = ?",
                responsable.getId(), annee.getId());
    }

    @AfterEach
    void effacer() {
        for (String sql : List.of("delete from livrable where projet_id in (select id from projet where groupe_id in "
                + "(select id from groupe where annee_id in " + ANNEE + "))",
                "delete from liste_jures where annee_id in " + ANNEE,
                "delete from jalon where annee_id in " + ANNEE,
                "delete from projet where groupe_id in (select id from groupe where annee_id in " + ANNEE + ")",
                "delete from groupe where annee_id in " + ANNEE,
                "delete from sujet where annee_id in " + ANNEE,
                "delete from annee_universitaire where libelle = '2087-2088'",
                "delete from filiere where code = 'ARCH'",
                "delete from departement where code = 'ARCH'",
                "delete from utilisateur where email like '%.archivage@insta.example'")) {
            jdbc.update(sql);
        }
    }

    @Test
    void unSujetNeSeModifieNiNeSeRetireNiNeSeSoumet() throws Exception {
        String corps = "{\"titre\":\"Autre titre\",\"description\":\"Une description\",\"objectifs\":\"Des objectifs\","
                + "\"domaine\":\"Réseaux\",\"nbEtudiants\":2,\"filiereIds\":[" + filiere.getId()
                + "],\"technologies\":[\"Linux\"]}";
        refuse(auteur, put("/api/sujets/" + brouillon).contentType(MediaType.APPLICATION_JSON).content(corps));
        refuse(auteur, delete("/api/sujets/" + brouillon));
        refuse(auteur, post("/api/sujets/" + brouillon + "/soumission"));
        assertThat(jdbc.queryForMap("select titre, statut from sujet where id = ?", brouillon))
                .containsEntry("TITRE", "Brouillon").containsEntry("STATUT", "BROUILLON");
        assertThat(jdbc.queryForObject("select count(*) from sujet_filiere where sujet_id = ?", Long.class, brouillon))
                .isOne();
    }

    @Test
    void unSujetNeSeValideNiNeSeRefuse() throws Exception {
        refuse(responsable, post("/api/sujets/" + soumis + "/validation"));
        refuse(responsable, post("/api/sujets/" + soumis + "/refus").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\"Motif fictif\"}"));
        assertThat(jdbc.queryForObject("select statut from sujet where id = ?", String.class, soumis))
                .isEqualTo("SOUMIS");
    }

    /** L'année est archivée juste après sa lecture par le service : le fichier ne doit pas être rangé. */
    @Test
    void unDepotRefuseNeRangeAucunFichier() throws Exception {
        doReturn(Optional.of(annee)).when(annees).findByActiveTrue();
        refuse(etudiant, post("/api/livrables/jalons/" + jalon).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-Nom-Fichier", "rapport.pdf")
                .content("%PDF-1.7\nun rapport fictif".getBytes(StandardCharsets.UTF_8)));
        verify(stockage, never()).ranger(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());
        assertThat(jdbc.queryForObject("select count(*) from livrable", Long.class)).isZero();
    }

    private void refuse(Utilisateur u, MockHttpServletRequestBuilder requete) throws Exception {
        mockMvc.perform(requete.with(jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'année 2087-2088" + AnneesArchivees.REFUS));
    }

    private Sujet sujet(String titre) {
        return garder(new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(filiere), List.of("Linux"))));
    }

    private Utilisateur compte(String prenom, Role role) {
        return garder(new Utilisateur("Essai", prenom, prenom + ".archivage@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
