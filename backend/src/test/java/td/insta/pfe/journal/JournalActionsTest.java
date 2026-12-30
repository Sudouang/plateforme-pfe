package td.insta.pfe.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeCritere;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeGrille;
import td.insta.pfe.evaluation.GrilleEvaluationService;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.CalendrierVoeux;

/**
 * US-55 : chaque action sensible laisse une ligne, et une seule, sans note, moyenne, motif ni e-mail ;
 * seul l'administrateur lit le journal. Les valeurs secrètes de l'essai (notes 13,25 et 17,75, moyennes
 * 15,35 et 11,45, motifs) ne ressemblent à rien d'autre : on les cherche dans la table elle-même.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class JournalActionsTest {

    private static final String JOURNAL = "/api/admin/journal";
    private static final String MOTIF = "Secretissime : le jury a confondu deux copies";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @Autowired
    private EntityManagerFactory emf;

    @Autowired
    private GrilleEvaluationService grilles;

    @Autowired
    private Journal journal;

    private Utilisateur brahim;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur idriss;
    private Utilisateur abdel;
    private Utilisateur fatime;
    private Utilisateur hawa;
    private Filiere rt;
    private Filiere ig;
    private AnneeUniversitaire annee;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        kaltouma = compte("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        idriss = compte("Saleh", "Idriss", Role.ENSEIGNANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, null));
        abdel = etudiant("Mahamat", "Abdel");
        fatime = etudiant("Ali", "Fatimé");
        hawa = etudiant("Ahmat", "Hawa");
        annee = annee(-60);
        AnneesArchivees.rendreActive(em, jdbc, annee, true);
    }

    // ---------- Chaque action, une ligne ----------

    @Test
    void validerOuRefuserUnSujetGardeSonTitreMemeSIlEstRetire() throws Exception {
        Long annuaire = soumis("Annuaire", rt, ig);
        Long capteurs = soumis("Capteurs", rt);
        ok(brahim, post("/api/sujets/" + annuaire + "/validation"));
        ok(brahim, json(post("/api/sujets/" + capteurs + "/refus"), "{\"motif\":\"" + MOTIF + "\"}"));
        // Déjà décidé : refusé, donc rien de plus.
        appeler(brahim, post("/api/sujets/" + annuaire + "/validation")).andExpect(status().isConflict());

        // L'auteur retire son sujet refusé : la ligne garde le titre.
        appeler(idriss, delete("/api/sujets/" + capteurs)).andExpect(status().is2xxSuccessful());
        assertThat(lignes()).containsExactly("SUJET_VALIDE | RESPONSABLE | IG, RT | Annuaire | null",
                "SUJET_REFUSE | RESPONSABLE | RT | Capteurs | null");
        rienDeSecret();
    }

    /** Un sujet importé est validé sans passer par « Valider » : on doit retrouver qui l'a validé. */
    @Test
    void unImportExcelLaisseUneLigneParSujetEtLaSimulationAucune() throws Exception {
        String[] annuaire = {"Annuaire", idriss.getEmail(), "Réseaux", "2", "RT", "Une description", "Des objectifs"};
        String[] capteurs = {"Capteurs", kaltouma.getEmail(), "Réseaux", "1", "RT", "Une description",
                "Des objectifs"};
        String[] inconnu = {"Paie", "inconnu@insta.example", "Réseaux", "1", "RT", "Une description",
                "Des objectifs"};
        importerSujets(true, annuaire, capteurs).andExpect(jsonPath("$.sujets", hasSize(2)));
        // Une seule ligne fautive empêche tout l'import.
        importerSujets(false, annuaire, inconnu).andExpect(jsonPath("$.erreurs", hasSize(1)));
        assertThat(lignes()).isEmpty();

        importerSujets(false, annuaire, capteurs).andExpect(jsonPath("$.importe").value(true));
        assertThat(lignes()).containsExactly("SUJET_VALIDE | RESPONSABLE | RT | Annuaire | Import Excel.",
                "SUJET_VALIDE | RESPONSABLE | RT | Capteurs | Import Excel.");
        assertThat(jdbc.queryForList("select distinct auteur_id from journal_action", Long.class))
                .containsExactly(brahim.getId());
        rienDeSecret();
    }

    @Test
    void lAffectationLaisseUneLigneParActionEtNonParGroupe() throws Exception {
        Long annuaire = valide("Annuaire");
        Long capteurs = valide("Capteurs");
        Long paie = valide("Paie");
        calendrier(5);
        voeux(abdel, annuaire);
        voeux(fatime, annuaire);
        moyenne(abdel, "15.35");
        moyenne(fatime, "11.45");
        jdbc.update("delete from calendrier_voeux");
        calendrier(-1);
        String adresse = "/api/affectations/" + rt.getId();
        ok(brahim, post(adresse + "/lancement"));
        ok(brahim, post(adresse + "/lancement"));

        Long groupe = jdbc.queryForObject("select groupe_id from affectation where sujet_id is null", Long.class);
        ok(brahim, json(put(adresse + "/groupes/" + groupe), sujet(capteurs)));
        // Le même sujet : rien ne change, rien ne s'écrit.
        ok(brahim, json(put(adresse + "/groupes/" + groupe), sujet(capteurs)));
        ok(brahim, json(put(adresse + "/groupes/" + groupe), sujet(null)));
        // Hawa n'avait pas de vœux ; sans sujet choisi, rien ne se passe.
        ok(brahim, json(put(adresse + "/etudiants/" + hawa.getId()), sujet(null)));
        ok(brahim, json(put(adresse + "/etudiants/" + hawa.getId()), sujet(paie)));
        ok(brahim, post(adresse + "/publication"));
        ok(brahim, json(put(adresse + "/groupes/" + groupe), sujet(capteurs)));
        appeler(brahim, post(adresse + "/publication")).andExpect(status().isConflict());

        String filiere = " | RESPONSABLE | RT | Réseaux et télécommunications | ";
        String ajustee = "AFFECTATION_AJUSTEE | RESPONSABLE | RT | ";
        assertThat(lignes()).containsExactly(
                "AFFECTATION_LANCEE" + filiere + "2 groupes, dont 1 avec un sujet.",
                "AFFECTATION_RELANCEE" + filiere + "2 groupes, dont 1 avec un sujet.",
                ajustee + "Fatimé Ali | Ancien sujet : aucun. Nouveau sujet : « Capteurs ».",
                ajustee + "Fatimé Ali | Ancien sujet : « Capteurs ». Nouveau sujet : aucun.",
                ajustee + "Hawa Ahmat | Ancien sujet : aucun. Nouveau sujet : « Paie ».",
                "AFFECTATION_PUBLIEE" + filiere + "3 groupes, dont 2 avec un sujet.",
                ajustee + "Fatimé Ali | Ancien sujet : aucun. Nouveau sujet : « Capteurs ».");
        rienDeSecret();
    }

    /** L'auteur est la personne qui change la date ; sans affectation à annuler, aucune ligne. */
    @Test
    void rouvrirLesVoeuxNEcritQueSiUneAffectationEstAnnulee() throws Exception {
        Long annuaire = valide("Annuaire");
        calendrier(5);
        voeux(abdel, annuaire);
        moyenne(abdel, "15.35");
        String plusTard = "{\"dateLimite\":\"" + Fuseau.aujourdhui().plusDays(3) + "\"}";
        String adresse = "/api/calendrier-voeux/" + rt.getId();
        ok(admin, json(put(adresse), plusTard));
        jdbc.update("update calendrier_voeux set date_limite = ?", Fuseau.aujourdhui().minusDays(1));
        ok(admin, json(put(adresse), plusTard));
        assertThat(lignes()).isEmpty();

        jdbc.update("update calendrier_voeux set date_limite = ?", Fuseau.aujourdhui().minusDays(1));
        ok(brahim, post("/api/affectations/" + rt.getId() + "/lancement"));
        ok(admin, json(put(adresse), plusTard));
        assertThat(jdbc.queryForObject("select count(*) from campagne_affectation", Long.class)).isZero();
        assertThat(lignes()).containsExactly(
                "AFFECTATION_LANCEE | RESPONSABLE | RT | Réseaux et télécommunications | "
                        + "1 groupe, dont 1 avec un sujet.",
                "AFFECTATION_ANNULEE | ADMINISTRATEUR | RT | Réseaux et télécommunications | "
                        + "Les vœux ont rouvert. 1 groupe.");
    }

    @Test
    void lesNotesLaissentUneLigneParEnregistrementSansAucuneNote() throws Exception {
        Long s = soutenance(Map.of(RoleJury.ENCADRANT, idriss));
        List<Long> criteres = criteres();
        noter(idriss, s, note(criteres.get(0), "13.25", null), note(criteres.get(1), "17.75", null))
                .andExpect(status().isOk());
        // Les mêmes notes : aucune ligne.
        noter(idriss, s, note(criteres.get(0), "13.25", "13.25")).andExpect(status().isOk());
        noter(idriss, s, note(criteres.get(0), "17.75", "13.25"), note(criteres.get(1), null, "17.75"))
                .andExpect(status().isOk());
        noter(idriss, s, note(criteres.get(1), "13.25", null)).andExpect(status().isOk());
        // Refusée : la note de départ n'est plus la bonne.
        noter(idriss, s, note(criteres.get(1), "2", "9")).andExpect(status().isConflict());

        String valider = "/api/soutenances/" + s + "/validation";
        ok(brahim, json(post(valider), "{\"versionNotes\":3}"));
        ok(brahim, json(post(valider + "/annulation"), "{\"validationId\":"
                + jdbc.queryForObject("select id from validation_notes", Long.class) + ",\"motif\":\"" + MOTIF
                + "\"}"));
        ok(brahim, json(post(valider), "{\"versionNotes\":3}"));
        String publier = "/api/filieres/" + rt.getId() + "/publication-resultats";
        String liste = JsonPath.read(ok(brahim, get(publier)).andReturn().getResponse().getContentAsString(),
                "$.liste");
        ok(brahim, json(post(publier), "{\"liste\":\"" + liste + "\"}"));

        String projet = " | RT | Annuaire (Abdel Mahamat et Fatimé Ali) | ";
        assertThat(lignes()).containsExactly(
                "NOTES_MODIFIEES | ENSEIGNANT" + projet + "Notes saisies : Rapport, Oral.",
                "NOTES_MODIFIEES | ENSEIGNANT" + projet + "Notes modifiées : Rapport. Notes effacées : Oral.",
                "NOTES_MODIFIEES | ENSEIGNANT" + projet + "Notes saisies : Oral.",
                "NOTES_VALIDEES | RESPONSABLE" + projet + "null",
                "VALIDATION_ANNULEE | RESPONSABLE" + projet + "null",
                "NOTES_VALIDEES | RESPONSABLE" + projet + "null",
                "RESULTATS_PUBLIES | RESPONSABLE | RT | Réseaux et télécommunications | 1 soutenance.");
        rienDeSecret();
    }

    @Test
    void lesMoyennesLaissentUneLigneParChangementEtUneParImport() throws Exception {
        saisir(abdel, "15.35");
        saisir(abdel, "15.35");
        saisir(abdel, "11.45");
        saisir(abdel, null);
        saisir(abdel, null);
        saisir(hawa, "11.45");
        String fichier = "Matricule;Moyenne\n" + matricule(abdel) + ";15,35\n" + matricule(fatime) + ";11,45\n"
                + matricule(hawa) + ";15,35\n";
        importer(fichier, true);
        importer(fichier, false);
        // Le même fichier une seconde fois ne change rien.
        importer(fichier, false);

        String eleve = " | RESPONSABLE | RT | Abdel Mahamat | null";
        assertThat(lignes()).containsExactly("MOYENNE_SAISIE" + eleve, "MOYENNE_MODIFIEE" + eleve,
                "MOYENNE_EFFACEE" + eleve, "MOYENNE_SAISIE | RESPONSABLE | RT | Hawa Ahmat | null",
                "MOYENNES_IMPORTEES | RESPONSABLE | RT | Réseaux et télécommunications | "
                        + "Moyennes saisies : 2. Moyennes modifiées : 1.");
        rienDeSecret();
    }

    // ---------- Lecture ----------

    @Test
    void seulLAdministrateurLitLeJournal() throws Exception {
        for (Utilisateur u : List.of(brahim, kaltouma, abdel, compte("Hissein", "Nour", Role.ENCADRANT_EXTERNE))) {
            appeler(u, get(JOURNAL)).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(JOURNAL)).andExpect(status().isUnauthorized());
        ok(admin, get(JOURNAL)).andExpect(jsonPath("$.lignes", empty())).andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.ouvertLe").isNotEmpty())
                .andExpect(jsonPath("$.annee.libelle").value(annee.getLibelle()));
        // Aucune adresse ne permet d'écrire, même à lui.
        for (AbstractMockHttpServletRequestBuilder<?> r : List.of(post(JOURNAL), put(JOURNAL),
                delete(JOURNAL))) {
            appeler(admin, r).andExpect(status().isMethodNotAllowed());
        }
    }

    /** Un juré devenu administrateur apprend qui a noté et quand, jamais une note. */
    @Test
    void unAdministrateurQuiSiegeNeLitAucuneNote() throws Exception {
        Long s = soutenance(Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.ENCADRANT, idriss));
        noter(idriss, s, note(criteres().get(0), "13.25", null)).andExpect(status().isOk());
        noter(kaltouma, s, note(criteres().get(0), "17.75", null)).andExpect(status().isOk());
        jdbc.update("update utilisateur set role = 'ADMINISTRATEUR' where id = ?", kaltouma.getId());
        em.clear();
        Utilisateur juree = em.find(Utilisateur.class, kaltouma.getId());

        String corps = ok(juree, get(JOURNAL)).andExpect(jsonPath("$.lignes[*].auteur",
                contains("Kaltouma Djibrine", "Idriss Saleh")))
                // Son rôle au moment de l'action, pas celui d'aujourd'hui.
                .andExpect(jsonPath("$.lignes[0].role").value("ENSEIGNANT"))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("13.25", "13,25", "17.75", "17,75", "@");
    }

    @Test
    void laPlusRecenteDAbordParTypeEtParPage() throws Exception {
        for (int i = 1; i <= 52; i++) {
            ecrire(i % 2 == 0 ? ActionJournal.MOYENNE_SAISIE : ActionJournal.SUJET_VALIDE, "Objet " + i);
        }
        ok(admin, get(JOURNAL)).andExpect(jsonPath("$.lignes", hasSize(50)))
                .andExpect(jsonPath("$.lignes[0].objet").value("Objet 52"))
                .andExpect(jsonPath("$.total").value(52)).andExpect(jsonPath("$.taille").value(50));
        ok(admin, get(JOURNAL + "?page=1"))
                .andExpect(jsonPath("$.lignes[*].objet", contains("Objet 2", "Objet 1")));
        ok(admin, get(JOURNAL + "?page=9")).andExpect(jsonPath("$.lignes", empty()))
                .andExpect(jsonPath("$.total").value(52));
        ok(admin, get(JOURNAL + "?page=-3")).andExpect(jsonPath("$.page").value(0));
        ok(admin, get(JOURNAL + "?action=SUJET_VALIDE")).andExpect(jsonPath("$.total").value(26))
                .andExpect(jsonPath("$.lignes[0].objet").value("Objet 51"));
        appeler(admin, get(JOURNAL + "?action=INCONNUE")).andExpect(status().isBadRequest());
    }

    @Test
    void uneAutreAnneeSeLitMemeArchiveeEtNeRecoitPlusRien() throws Exception {
        ecrire(ActionJournal.SUJET_VALIDE, "Annuaire");
        AnneeUniversitaire suivante = annee(300);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);

        // Aucune année active : le choix reste.
        ok(admin, get(JOURNAL)).andExpect(jsonPath("$.annee").value(nullValue()))
                .andExpect(jsonPath("$.annees[*].id", contains(id(suivante), id(annee))))
                .andExpect(jsonPath("$.lignes", empty()));
        String celleLa = JOURNAL + "?anneeId=" + annee.getId();
        ok(admin, get(celleLa)).andExpect(jsonPath("$.annee.etat").value("NON_ACTIVE"))
                .andExpect(jsonPath("$.lignes[*].objet", contains("Annuaire")));
        appeler(admin, get(JOURNAL + "?anneeId=999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Année universitaire introuvable."));

        AnneesArchivees.archiver(em, jdbc, annee, admin);
        ok(admin, get(celleLa)).andExpect(jsonPath("$.annee.etat").value("ARCHIVEE"))
                .andExpect(jsonPath("$.lignes[*].objet", contains("Annuaire")));
        AnneeUniversitaire archivee = em.find(AnneeUniversitaire.class, annee.getId());
        assertThat(catchThrowable(() -> journal.noter(ActionJournal.SUJET_VALIDE,
                admin.getId(), archivee, "RT", "Trop tard", null))).hasMessageContaining("est archivée");
    }

    /** Une année non active refuse l'action, et le journal reste vide. */
    @Test
    void uneActionRefuseeHorsDeLAnneeActiveNEcritRien() throws Exception {
        Long s = soumis("Annuaire", rt);
        AnneesArchivees.rendreActive(em, jdbc, annee, false);
        appeler(brahim, post("/api/sujets/" + s + "/validation")).andExpect(status().isConflict());
        appeler(brahim, json(put("/api/moyennes/" + rt.getId() + "/" + abdel.getId()), "{\"moyenne\":12}"))
                .andExpect(status().isConflict());
        assertThat(lignes()).isEmpty();
    }

    @Test
    void leNombreDeRequetesNeDependPasDuNombreDeLignes() throws Exception {
        ecrire(ActionJournal.SUJET_VALIDE, "Seule");
        long une = requetes();
        for (int i = 0; i < 60; i++) {
            Utilisateur autre = compte("Auteur" + i, "Essai", Role.RESPONSABLE);
            journal.noter(ActionJournal.SUJET_VALIDE, autre.getId(), em.find(AnneeUniversitaire.class,
                    annee.getId()), "RT", "Objet " + i, null);
        }
        // Une requête de plus au maximum : le total, inutile quand tout tient sur la première page.
        assertThat(requetes()).isBetween(une, une + 1).isLessThan(6);
    }

    // ---------- Outils ----------

    /** Tout ce que la table garde, sauf les identifiants et la date, dans l'ordre d'écriture. */
    private List<String> lignes() {
        em.flush();
        return jdbc.query("select * from journal_action order by id", (r, i) -> String.join(" | ",
                r.getString("action"), r.getString("role_auteur"), r.getString("filieres"), r.getString("objet"),
                String.valueOf(r.getString("detail"))));
    }

    /** Cherché dans toutes les colonnes de la table, y compris celles ajoutées plus tard. */
    private void rienDeSecret() {
        em.flush();
        List<String> textes = new ArrayList<>();
        jdbc.queryForList("select * from journal_action").forEach(l -> l.forEach((colonne, valeur) -> {
            if (!colonne.equalsIgnoreCase("date_action")) {
                textes.add(String.valueOf(valeur));
            }
        }));
        assertThat(textes).isNotEmpty().allSatisfy(t -> assertThat(t).doesNotContain("@", "Secretissime", "confondu")
                .doesNotContainPattern("\\d[.,]\\d"));
    }

    private void ecrire(ActionJournal action, String objet) {
        journal.noter(action, brahim.getId(), em.find(AnneeUniversitaire.class, annee.getId()), "RT", objet, null);
    }

    private static int id(AnneeUniversitaire a) {
        return a.getId().intValue();
    }

    private long requetes() throws Exception {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        em.flush();
        em.clear();
        stats.setStatisticsEnabled(true);
        stats.clear();
        ok(admin, get(JOURNAL));
        long n = stats.getPrepareStatementCount();
        stats.setStatisticsEnabled(false);
        return n;
    }

    private ResultActions ok(Utilisateur u, AbstractMockHttpServletRequestBuilder<?> requete) throws Exception {
        return appeler(u, requete).andExpect(status().isOk());
    }

    private ResultActions appeler(Utilisateur u, AbstractMockHttpServletRequestBuilder<?> requete) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(requete.with(jwt()
                .jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    private static AbstractMockHttpServletRequestBuilder<?> json(AbstractMockHttpServletRequestBuilder<?> requete,
            String corps) {
        requete.contentType(MediaType.APPLICATION_JSON).content(corps);
        return requete;
    }

    private static String sujet(Long id) {
        return "{\"sujetId\":" + id + ",\"forcer\":true}";
    }

    private static String note(Long critere, String valeur, String precedente) {
        return "{\"critereId\":" + critere + ",\"valeur\":" + valeur + ",\"precedente\":" + precedente + "}";
    }

    private ResultActions noter(Utilisateur jure, Long soutenance, String... notes) throws Exception {
        return appeler(jure, json(put("/api/soutenances/" + soutenance + "/mes-notes"),
                "{\"versionGrille\":0,\"notes\":[" + String.join(",", notes) + "]}"));
    }

    private void saisir(Utilisateur etudiant, String moyenne) throws Exception {
        ok(brahim, json(put("/api/moyennes/" + rt.getId() + "/" + etudiant.getId()), "{\"moyenne\":" + moyenne
                + "}"));
    }

    private void importer(String fichier, boolean simulation) throws Exception {
        ok(brahim, multipart("/api/moyennes/" + rt.getId() + "/import").file(new MockMultipartFile("fichier",
                "moyennes.csv", "text/csv", fichier.getBytes(StandardCharsets.UTF_8)))
                .param("simulation", String.valueOf(simulation)));
    }

    private ResultActions importerSujets(boolean simulation, String[]... sujets) throws Exception {
        return ok(brahim, multipart("/api/sujets/import").file(new MockMultipartFile("fichier", "sujets.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ClasseurSujets.de(sujets)))
                .param("simulation", String.valueOf(simulation)));
    }

    private void voeux(Utilisateur etudiant, Long... ids) throws Exception {
        String liste = Arrays.stream(ids).map(String::valueOf).collect(Collectors.joining(","));
        ok(etudiant, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + liste + "]}"));
    }

    private void moyenne(Utilisateur etudiant, String valeur) {
        em.persist(new MoyenneEtudiant(etudiant.getId(), annee.getId(), new BigDecimal(valeur),
                em.getReference(Utilisateur.class, brahim.getId())));
        em.flush();
    }

    private void calendrier(int jours) {
        em.persist(new CalendrierVoeux(em.getReference(Filiere.class, rt.getId()),
                em.getReference(AnneeUniversitaire.class, annee.getId()), Fuseau.aujourdhui().plusDays(jours),
                em.getReference(Utilisateur.class, brahim.getId())));
        em.flush();
        em.clear();
    }

    /** La grille « Rapport » et « Oral », puis une soutenance publiée d'Abdel et Fatimé, déjà commencée. */
    private Long soutenance(Map<RoleJury, Utilisateur> jury) {
        grilles.enregistrer(brahim.getId(), rt.getId(), new DemandeGrille(null,
                List.of(new DemandeCritere(null, "Rapport", BigDecimal.valueOf(60)),
                        new DemandeCritere(null, "Oral", BigDecimal.valueOf(40)))));
        AnneeUniversitaire a = em.find(AnneeUniversitaire.class, annee.getId());
        Filiere f = em.find(Filiere.class, rt.getId());
        Groupe g = garder(GroupesEssai.binome(a, f, em.find(Utilisateur.class, abdel.getId()),
                em.find(Utilisateur.class, fatime.getId())));
        Projet p = garder(new Projet(g, em.find(Sujet.class, valide("Annuaire"))));
        Long id = PlanningsEssai.avecJury(em, f, a, p, em.find(Utilisateur.class, brahim.getId()), jury.entrySet()
                .stream().collect(Collectors.toMap(Map.Entry::getKey,
                        e -> em.find(Utilisateur.class, e.getValue().getId()))), true);
        em.clear();
        return id;
    }

    private List<Long> criteres() {
        return jdbc.queryForList("select id from critere order by id", Long.class);
    }

    private Long soumis(String titre, Filiere... visees) {
        Sujet s = nouveau(titre, visees);
        s.soumettre();
        em.flush();
        return s.getId();
    }

    private Long valide(String titre) {
        Sujet s = nouveau(titre, rt);
        s.soumettre();
        s.valider(em.getReference(Utilisateur.class, brahim.getId()));
        em.flush();
        return s.getId();
    }

    private Sujet nouveau(String titre, Filiere... visees) {
        return garder(new Sujet(em.getReference(Utilisateur.class, idriss.getId()),
                em.getReference(AnneeUniversitaire.class, annee.getId()),
                new Sujet.Contenu(titre, "Une description", "Des objectifs", null, "Réseaux", 1,
                        Arrays.stream(visees).map(f -> em.getReference(Filiere.class, f.getId())).toList(),
                        List.of("Linux"))));
    }

    private AnneeUniversitaire annee(int debutDansJours) {
        LocalDate debut = Fuseau.aujourdhui().plusDays(debutDansJours);
        return garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
    }

    private static String matricule(Utilisateur u) {
        return "RT-" + u.getNom().toUpperCase();
    }

    private Utilisateur etudiant(String nom, String prenom) {
        Utilisateur u = compte(nom, prenom, Role.ETUDIANT);
        garder(new ProfilEtudiant(u, matricule(u), rt));
        return u;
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
