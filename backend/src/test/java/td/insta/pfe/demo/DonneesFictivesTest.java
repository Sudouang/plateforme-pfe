package td.insta.pfe.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.compte.ProfilExterneRepository;
import td.insta.pfe.evaluation.Critere;
import td.insta.pfe.evaluation.GrilleEvaluationRepository;
import td.insta.pfe.profil.SpecialiteRepository;
import td.insta.pfe.soutenance.Salle;
import td.insta.pfe.soutenance.SalleRepository;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Générateur de données fictives (US-07). Base H2 à part : les données créées au démarrage
 * ne doivent pas se mêler à celles des autres classes de test.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "app.donnees-fictives.mot-de-passe=Demo2026insta"})
@AutoConfigureMockMvc
class DonneesFictivesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DonneesFictives generateur;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private ProfilEtudiantRepository etudiants;

    @Autowired
    private ProfilEnseignantRepository enseignants;

    @Autowired
    private ProfilExterneRepository externes;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SalleRepository salles;

    @Autowired
    private SpecialiteRepository specialites;

    @Autowired
    private GrilleEvaluationRepository grilles;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void creeLaStructureEtLesComptesDemandes() {
        transaction.executeWithoutResult(s -> {
            assertThat(departements.findAll()).extracting(d -> d.getCode()).containsExactlyInAnyOrder("GI", "GC", "GE");
            List<Filiere> toutes = filieres.findAll();
            assertThat(toutes).hasSize(6);
            assertThat(toutes).allSatisfy(f -> {
                assertThat(f.getResponsable()).isNotNull();
                assertThat(f.getResponsable().getRole()).isEqualTo(Role.RESPONSABLE);
            });

            List<ProfilEtudiant> lesEtudiants = etudiants.findAll();
            assertThat(lesEtudiants).hasSize(60);
            Map<String, Long> parFiliere = lesEtudiants.stream()
                    .collect(Collectors.groupingBy(p -> p.getFiliere().getCode(), Collectors.counting()));
            assertThat(parFiliere).hasSize(6).allSatisfy((code, n) -> assertThat(n).isEqualTo(10));
            assertThat(lesEtudiants).allSatisfy(p -> assertThat(p.getMatricule()).startsWith("FICT-"));

            List<ProfilEnseignant> lesEnseignants = enseignants.findAll();
            assertThat(lesEnseignants).hasSize(15);
            assertThat(lesEnseignants.stream().filter(p -> p.getUtilisateur().getRole() == Role.RESPONSABLE)).hasSize(6);
            // US-74 : deux spécialités fictives par enseignant ou responsable.
            assertThat(lesEnseignants).allSatisfy(p -> assertThat(specialites.findByUtilisateurId(p.getId()))
                    .hasSize(2));

            List<Utilisateur> comptes = utilisateurs.findAll();
            assertThat(comptes).hasSize(77).allSatisfy(u -> {
                assertThat(u.getEmail()).endsWith(".example");
                assertThat(u.isActif()).isTrue();
            });
            assertThat(comptes.stream().map(Utilisateur::getEmail).distinct()).hasSize(77);

            // US-19 : deux encadrants externes d'entreprises inventées.
            List<ProfilExterne> lesExternes = externes.findAll();
            assertThat(lesExternes).extracting(ProfilExterne::getEntreprise)
                    .containsExactlyInAnyOrder("Exemple Télécom SA", "Exemple Énergie SARL");
            assertThat(lesExternes).allSatisfy(p -> {
                assertThat(p.getUtilisateur().getRole()).isEqualTo(Role.ENCADRANT_EXTERNE);
                assertThat(p.getUtilisateur().getEmail()).doesNotEndWith("@insta.example");
            });

            // US-38 : 4 salles fictives actives, comme le jeu réaliste du cahier des charges (§ 10.1).
            assertThat(salles.findAll()).hasSize(4).allSatisfy(salle -> {
                assertThat(salle.isActif()).isTrue();
                assertThat(salle.getCapacite()).isPositive();
            });
            assertThat(salles.findAll()).extracting(Salle::getNom)
                    .containsExactlyInAnyOrder("Salle A", "Salle B", "Salle C", "Amphithéâtre");

            assertThat(annees.findByActiveTrue()).get().extracting(a -> a.getLibelle()).isEqualTo("2025-2026");
        });
    }

    /** US-49 : une seule filière a une grille, dont chaque critère se dit fictif. */
    @Test
    void creeUneGrilleDEvaluationPresenteeCommeFictive() {
        transaction.executeWithoutResult(s -> assertThat(grilles.findAll()).singleElement().satisfies(g -> {
            assertThat(g.getFiliere().getCode()).isEqualTo("GL");
            assertThat(g.getCriteres()).allSatisfy(c -> assertThat(c.getLibelle()).endsWith("(fictif)"));
            assertThat(g.getCriteres().stream().mapToInt(Critere::getPonderation).sum()).isEqualTo(100);
        }));
    }

    @Test
    void unCompteFictifPeutSeConnecter() throws Exception {
        String email = transaction.execute(s -> etudiants.findAll().getFirst().getUtilisateur().getEmail());
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"motDePasse\":\"Demo2026insta\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.role").value("ETUDIANT"));
    }

    @Test
    void relancerLeGenerateurNeDupliqueRien() throws Exception {
        generateur.run(new DefaultApplicationArguments());
        assertThat(utilisateurs.count()).isEqualTo(77);
        assertThat(filieres.count()).isEqualTo(6);
        assertThat(salles.count()).isEqualTo(4);
        assertThat(grilles.count()).isEqualTo(1);
    }
}
