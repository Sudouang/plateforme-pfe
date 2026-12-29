package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-52 : publication des résultats de RT. « Annuaire » (binôme) est à valider par Brahim, responsable ;
 * il siège pour « Capteurs », que l'administrateur valide. « Supervision » attend une note, et « Drone »
 * n'est pas placé. Les notes finales, 13,75 et 17,25, ne doivent apparaître nulle part.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
@ExtendWith(OutputCaptureExtension.class)
class PublicationResultatsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @Autowired
    private ApplicationEvents evenements;

    private Utilisateur brahim;
    private Utilisateur haoua;
    private Utilisateur admin;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur kaltouma;
    private Utilisateur nour;
    private Utilisateur abdel;
    private Utilisateur fatime;
    private Utilisateur hawa;
    private AnneeUniversitaire annee;
    private Filiere rt;
    private Filiere ig;
    private GrilleEvaluation grille;
    private Long annuaire;
    private Long capteurs;
    private Long supervision;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        haoua = compte("Issa", "Haoua", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        mariam = compte("Moussa", "Mariam", Role.ENSEIGNANT);
        idriss = compte("Saleh", "Idriss", Role.ENSEIGNANT);
        kaltouma = compte("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        nour = compte("Hissein", "Nour", Role.ENCADRANT_EXTERNE);
        abdel = compte("Mahamat", "Abdel", Role.ETUDIANT);
        fatime = compte("Ali", "Fatimé", Role.ETUDIANT);
        hawa = compte("Ahmat", "Hawa", Role.ETUDIANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, haoua));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        annee = garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        em.flush();
        jdbc.update("update annee_universitaire set active = true where id = ?", annee.getId());
        em.refresh(annee);
        grille = garder(new GrilleEvaluation(rt, annee, brahim, List.of(new LigneGrille(null, "Travail", 100))));
        annuaire = PlanningsEssai.avecJury(em, rt, annee, projet("Annuaire", GroupesEssai.binome(annee, rt, abdel,
                fatime)), brahim, Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.RAPPORTEUR, mariam), true);
        capteurs = PlanningsEssai.ajouter(em, annuaire, projet("Capteurs", new Groupe(annee, rt, hawa)),
                Map.of(RoleJury.PRESIDENT, brahim, RoleJury.RAPPORTEUR, mariam));
        supervision = PlanningsEssai.ajouter(em, annuaire, projet("Supervision", new Groupe(annee, rt,
                compte("Saleh", "Ali", Role.ETUDIANT))), Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.RAPPORTEUR,
                        idriss));
        Projet drone = projet("Drone", new Groupe(annee, rt, compte("Adoum", "Zara", Role.ETUDIANT)));
        em.flush();
        jdbc.update("insert into soutenance_non_placee (planning_id, projet_id, motif) select planning_id, ?, "
                + "'Aucun créneau' from soutenance where id = ?", drone.getId(), annuaire);
        // Notes finales : 13,75 pour « Annuaire », 17,25 pour « Capteurs ».
        noter(annuaire, kaltouma, "14.25");
        noter(annuaire, mariam, "13.25");
        noter(capteurs, brahim, "17.25");
        noter(capteurs, mariam, "17.25");
        noter(supervision, kaltouma, "11.75");
        jdbc.update("insert into profil_etudiant (utilisateur_id, matricule, filiere_id) values (?, 'RT-FICTIF', ?)",
                abdel.getId(), rt.getId());
        em.clear();
    }

    @Test
    void lApercuNommeCeQuiSeraPublieEtLeResteAvecLaRaison() throws Exception {
        valider(brahim, annuaire);
        String corps = apercu(brahim).andExpect(status().isOk())
                .andExpect(jsonPath("$.aPublier[*].projet", contains("Annuaire")))
                .andExpect(jsonPath("$.aPublier[0].etudiants", contains("Abdel Mahamat", "Fatimé Ali")))
                .andExpect(jsonPath("$.nonPublies[*].projet", containsInAnyOrder("Capteurs", "Supervision", "Drone")))
                .andExpect(jsonPath("$.nonPublies[?(@.projet == 'Capteurs')].raison", contains("NON_VALIDEE")))
                .andExpect(jsonPath("$.nonPublies[?(@.projet == 'Drone')].raison", contains("NON_PLACEE")))
                .andExpect(jsonPath("$.nonPublies[?(@.raison == 'NOTE_MANQUANTE' && @.projet == 'Supervision' "
                        + "&& @.notesSaisies == 1 && @.notesAttendues == 2)]", hasSize(1)))
                .andExpect(jsonPath("$.dejaPublies").value(0)).andExpect(jsonPath("$.aPrevenir").value(2))
                .andExpect(jsonPath("$.nonPrevenus", empty())).andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("13.75", "17.25");
        assertThat(evenements.stream(ResultatPublie.class)).isEmpty();
    }

    @Test
    void laPublicationPrevientLeBinomeSansLaNoteEtDevientDefinitive(CapturedOutput journal) throws Exception {
        valider(brahim, annuaire);
        publier(brahim, liste(brahim)).andExpect(status().isOk()).andExpect(jsonPath("$.publies").value(1))
                .andExpect(jsonPath("$.prevenus").value(2)).andExpect(jsonPath("$.nonPrevenus", empty()));

        assertThat(evenements.stream(ResultatPublie.class)).extracting(ResultatPublie::email)
                .containsExactlyInAnyOrder(abdel.getEmail(), fatime.getEmail());
        em.flush();
        assertThat(jdbc.queryForList("select titre || ' ' || message || ' ' || lien from notification", String.class))
                .hasSize(2).allSatisfy(n -> assertThat(n).isEqualTo("Résultat de votre soutenance publié "
                        + "Le résultat de la soutenance de votre projet « Annuaire » est publié. Consultez-le dans "
                        + "la plateforme, page « Mes soutenances ». /soutenances/mes-soutenances"));
        assertThat(messages(journal)).anyMatch(m -> m.startsWith("Résultats de RT publiés : 1 soutenance(s), 2 "))
                .noneMatch(m -> m.contains("13.75") || m.contains("13,75") || m.contains(abdel.getEmail()));

        resultats(brahim).andExpect(jsonPath(soutenance("Annuaire") + ".validation.publieePar",
                contains("Brahim Oumar")));
        poster(brahim, "/api/soutenances/" + annuaire + "/validation/annulation", "{\"validationId\":"
                + validation(annuaire) + ",\"motif\":\"Motif fictif assez long\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(endsWith(
                        " : la validation ne s'annule plus.")));
        assertThat(jdbc.queryForObject("select count(*) from validation_notes where active", Long.class)).isOne();
    }

    @Test
    void uneSecondePublicationNePrevientQueLesNouveauxEtudiants() throws Exception {
        valider(brahim, annuaire);
        String premiere = liste(brahim);
        publier(brahim, premiere).andExpect(status().isOk());
        // La même liste, renvoyée par un double clic ou une autre fenêtre, ne publie rien de plus.
        publier(brahim, premiere).andExpect(status().isConflict());

        apercu(brahim).andExpect(jsonPath("$.aPublier", empty())).andExpect(jsonPath("$.dejaPublies").value(1));
        publier(brahim, liste(brahim)).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Aucun résultat à publier pour RT : validez d'abord les notes d'au moins une soutenance."));

        valider(admin, capteurs);
        publier(admin, liste(admin)).andExpect(status().isOk()).andExpect(jsonPath("$.publies").value(1))
                .andExpect(jsonPath("$.prevenus").value(1));
        assertThat(evenements.stream(ResultatPublie.class)).extracting(ResultatPublie::email)
                .containsExactlyInAnyOrder(abdel.getEmail(), fatime.getEmail(), hawa.getEmail());
    }

    @Test
    void uneListeChangeeDepuisLAffichageEstRefusee() throws Exception {
        valider(brahim, annuaire);
        String affichee = liste(brahim);
        // La dernière note de « Supervision » arrive : elle passe de « note manquante » à « pas validée ».
        noter(supervision, idriss, "12");
        publier(brahim, affichee).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "La liste des résultats à publier a changé depuis votre affichage : rien n'a été publié. Vérifiez la "
                        + "nouvelle liste avant de publier."));
        assertThat(evenements.stream(ResultatPublie.class)).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from validation_notes where publiee_le is not null",
                Long.class)).isZero();
    }

    /** H-42 : il publie la filière, et le détail de son propre jury ne s'ouvre qu'à ce moment. */
    @Test
    void leResponsableJurePublieEtLitAlorsLeDetail() throws Exception {
        valider(admin, capteurs);
        String detail = soutenance("Capteurs");
        resultats(brahim).andExpect(jsonPath(detail + ".vousSiegez", contains(true)))
                .andExpect(jsonPath(detail + ".jury[*].notes[0]", contains(17.25)))
                .andExpect(jsonPath(detail + ".quiValide", contains(notNullValue())));
        publier(brahim, liste(brahim)).andExpect(status().isOk());
        resultats(brahim).andExpect(jsonPath(detail + ".vousSiegez", contains(true)))
                .andExpect(jsonPath(detail + ".jury[*].notes[0]", contains(17.25, 17.25)))
                .andExpect(jsonPath(detail + ".quiValide", contains(nullValue())));
    }

    @Test
    void unCompteDesactiveNEstPasPrevenuEtLEcranLeDit() throws Exception {
        jdbc.update("update utilisateur set actif = false where id = ?", fatime.getId());
        valider(brahim, annuaire);
        apercu(brahim).andExpect(jsonPath("$.aPrevenir").value(1))
                .andExpect(jsonPath("$.nonPrevenus", contains("Fatimé Ali")));
        publier(brahim, liste(brahim)).andExpect(status().isOk()).andExpect(jsonPath("$.prevenus").value(1))
                .andExpect(jsonPath("$.nonPrevenus", contains("Fatimé Ali")));
        assertThat(evenements.stream(ResultatPublie.class)).extracting(ResultatPublie::email)
                .containsExactly(abdel.getEmail());
    }

    @Test
    void lesDroitsLePerimetreEtLePlanningSontControles() throws Exception {
        valider(brahim, annuaire);
        for (Utilisateur u : List.of(kaltouma, nour, abdel)) {
            apercu(u).andExpect(status().isForbidden());
            publier(u, "x").andExpect(status().isForbidden());
        }
        mockMvc.perform(get(url(rt))).andExpect(status().isUnauthorized());
        apercu(haoua).andExpect(status().isNotFound());
        publier(haoua, "x").andExpect(status().isNotFound());
        publier(admin, liste(admin)).andExpect(status().isOk());

        // IG n'a pas de planning ; celui de RT n'est plus publié ; puis aucune année active.
        String nonPublie = "n'est pas publié : il n'y a aucun résultat à publier.";
        envoyer(haoua, get(url(ig))).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Le planning des soutenances de IG " + nonPublie));
        jdbc.update("update planning set publie_le = null, publie_par_id = null");
        apercu(brahim).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Le planning des soutenances de RT " + nonPublie));
        jdbc.update("update annee_universitaire set active = null");
        apercu(brahim).andExpect(status().isConflict());
    }

    /** Critères de l'US-52 et de l'US-53 : rien avant la publication, seulement sa propre note après. */
    @Test
    void lEtudiantNeLitRienAvantLaPublicationPuisSeulementSaNote() throws Exception {
        valider(brahim, annuaire);
        valider(admin, capteurs);
        lesAutresPagesNeDonnentAucuneNote();
        assertThat(mesResultats(abdel)).isEqualTo("[]");

        publier(brahim, liste(brahim)).andExpect(status().isOk());
        lesAutresPagesNeDonnentAucuneNote();
        assertThat(mesResultats(abdel)).contains("\"noteFinale\":13.75").doesNotContain("17.25", "14.25", "13.25");
        assertThat(mesResultats(hawa)).contains("\"noteFinale\":17.25").doesNotContain("13.75");
    }

    private String mesResultats(Utilisateur u) throws Exception {
        return envoyer(u, get("/api/soutenances/mes-resultats")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
    }

    private void lesAutresPagesNeDonnentAucuneNote() throws Exception {
        for (String refusee : List.of("/api/filieres/resultats", url(rt),
                "/api/soutenances/" + annuaire + "/mes-notes", "/api/soutenances/" + annuaire + "/proces-verbal",
                "/api/filieres/" + rt.getId() + "/grille-evaluation", "/api/plannings")) {
            envoyer(abdel, get(refusee)).andExpect(status().isForbidden());
        }
        poster(abdel, "/api/soutenances/" + annuaire + "/validation", "{}").andExpect(status().isForbidden());
        for (String permise : List.of("/api/soutenances/mes-soutenances", "/api/notifications",
                "/api/tableau-de-bord/etudiant")) {
            // Sans les heures : « 14:40:14.252303 » contient « 14.25 » par hasard.
            assertThat(envoyer(abdel, get(permise)).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString().replaceAll("T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?", ""))
                    .doesNotContain("13.75", "13,75", "14.25", "13.25", "noteFinale");
        }
    }

    /** Les messages du journal, sans leur heure (« 13:13.75… ») ni les pages affichées par MockMvc. */
    private static List<String> messages(CapturedOutput journal) {
        return journal.getAll().lines().filter(l -> l.contains(" --- [")).map(l -> l.substring(l.indexOf(" : ") + 3))
                .toList();
    }

    /** L'ordre des soutenances dépend des salles d'essai : on les cherche par projet. */
    private static String soutenance(String projet) {
        return "$.filieres[0].soutenances[?(@.projet == '" + projet + "')]";
    }

    private static String url(Filiere f) {
        return "/api/filieres/" + f.getId() + "/publication-resultats";
    }

    private ResultActions apercu(Utilisateur u) throws Exception {
        return envoyer(u, get(url(rt)));
    }

    private String liste(Utilisateur u) throws Exception {
        return JsonPath.read(apercu(u).andReturn().getResponse().getContentAsString(), "$.liste");
    }

    private ResultActions publier(Utilisateur u, String liste) throws Exception {
        return poster(u, url(rt), "{\"liste\":\"" + liste + "\"}");
    }

    private ResultActions resultats(Utilisateur u) throws Exception {
        return envoyer(u, get("/api/filieres/resultats"));
    }

    private void valider(Utilisateur u, Long soutenance) throws Exception {
        poster(u, "/api/soutenances/" + soutenance + "/validation", "{\"versionNotes\":0}")
                .andExpect(status().isOk());
    }

    private Long validation(Long soutenance) {
        return jdbc.queryForObject("select id from validation_notes where active and soutenance_id = ?", Long.class,
                soutenance);
    }

    private ResultActions poster(Utilisateur u, String adresse, String corps) throws Exception {
        return envoyer(u, post(adresse).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private ResultActions envoyer(Utilisateur u, MockHttpServletRequestBuilder requete) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(requete.with(jwt()
                .jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    private void noter(Long soutenance, Utilisateur jure, String valeur) {
        garder(new Note(em.find(Soutenance.class, soutenance).getMembres().stream()
                .filter(m -> m.getUtilisateur().getId().equals(jure.getId())).findFirst().orElseThrow(),
                em.find(GrilleEvaluation.class, grille.getId()).getCriteres().getFirst(), new BigDecimal(valeur),
                Instant.now()));
        em.flush();
    }

    private Projet projet(String titre, Groupe groupe) {
        Sujet s = new Sujet(idriss, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(brahim);
        return garder(new Projet(garder(groupe), garder(s)));
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return garder(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
