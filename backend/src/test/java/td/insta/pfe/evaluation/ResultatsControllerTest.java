package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.hamcrest.CustomMatcher;
import org.hamcrest.Matcher;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.MembreJury;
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
 * US-51 : avancement, note finale, détail par juré et procès-verbal. US-52 : validation et annulation. Brahim est responsable de RT : il ne siège pas pour
 * « Annuaire », mais préside « Capteurs ». Haoua est responsable d'IG.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ResultatsControllerTest {

    private static final String MOTIF = "Le président a inversé deux notes (fictif)";

    private static final String URL = "/api/filieres/resultats";
    private static final String ANNUAIRE = "$.filieres[0].soutenances[0]";
    private static final String CAPTEURS = "$.filieres[0].soutenances[1]";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @Autowired
    private EntityManagerFactory emf;

    @MockitoBean
    private Clock horloge;

    private Utilisateur brahim;
    private Utilisateur haoua;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur nour;
    private Utilisateur abdel;
    private AnneeUniversitaire annee;
    private Filiere rt;
    private Filiere ig;
    private GrilleEvaluation grille;
    private Long annuaire;
    private Long capteurs;
    private LocalDate jour;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        haoua = compte("Issa", "Haoua", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        kaltouma = compte("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        mariam = compte("Moussa", "Mariam", Role.ENSEIGNANT);
        idriss = compte("Saleh", "Idriss", Role.ENSEIGNANT);
        nour = compte("Hissein", "Nour", Role.ENCADRANT_EXTERNE);
        abdel = compte("Mahamat", "Abdel", Role.ETUDIANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, haoua));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        annee = garder(new AnneeUniversitaire(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        em.flush();
        jdbc.update("update annee_universitaire set active = true where id = ?", annee.getId());
        em.refresh(annee);
        jour = debut.plusDays(7);
        grille = garder(new GrilleEvaluation(rt, annee, brahim,
                List.of(new LigneGrille(null, "Rapport", 30), new LigneGrille(null, "Travail", 40),
                        new LigneGrille(null, "Oral", 20), new LigneGrille(null, "Questions", 10))));
        annuaire = PlanningsEssai.avecJury(em, rt, annee, projet("Annuaire", idriss, abdel), brahim,
                Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.RAPPORTEUR, mariam, RoleJury.ENCADRANT, idriss), true);
        capteurs = PlanningsEssai.ajouter(em, annuaire,
                projet("Capteurs", idriss, compte("Ahmat", "Hawa", Role.ETUDIANT)),
                Map.of(RoleJury.PRESIDENT, brahim, RoleJury.RAPPORTEUR, mariam, RoleJury.ENCADRANT, idriss));
        heure(LocalTime.of(8, 30));
    }

    /** US-54 : avant d'archiver, les notes manquantes ou non validées se signalent ; validées sans être publiées, elles bloquent. */
    @Test
    void leControleDeLAnneeSuitLEtatDesNotesSansEnDonnerAucune() throws Exception {
        controle().andExpect(jsonPath("$.blocages", hasSize(0)))
                .andExpect(jsonPath("$.avertissements[*].titre", contains("2 soutenances ont des notes manquantes")));

        toutNoter(annuaire);
        controle().andExpect(jsonPath("$.avertissements[*].titre", contains("1 soutenance a des notes non validées",
                "1 soutenance a des notes manquantes")))
                .andExpect(jsonPath("$.avertissements[0].elements", contains("« Annuaire », RT")));

        valider(brahim, annuaire, 0).andExpect(status().isOk());
        String corps = controle()
                .andExpect(jsonPath("$.blocages[*].titre", contains("1 résultat validé n'est pas publié")))
                .andExpect(jsonPath("$.blocages[0].conseil").value(
                        "Le responsable de la filière doit publier tant que l'année est active."))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("13.69", "13,69");

        jdbc.update("update annee_universitaire set active = null where id = ?", annee.getId());
        controle().andExpect(jsonPath("$.blocages[0].conseil").value(startsWith("Rendez " + annee.getLibelle()
                + " active, demandez au responsable de publier les résultats")));

        jdbc.update("update validation_notes set publiee_le = current_timestamp, publiee_par_id = ?", brahim.getId());
        controle().andExpect(jsonPath("$.blocages", hasSize(0)));

        // Sans grille d'évaluation, aucune note n'a pu être donnée : elles manquent toutes.
        jdbc.update("delete from note");
        jdbc.update("delete from critere");
        jdbc.update("delete from grille_evaluation");
        jdbc.update("delete from validation_notes");
        controle().andExpect(jsonPath("$.avertissements[*].titre", contains("2 soutenances ont des notes manquantes")));
    }

    private ResultActions controle() throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get("/api/admin/annees/" + annee.getId() + "/controle").with(en(admin)))
                .andExpect(status().isOk());
    }

    @Test
    void toutNoteLaNoteFinaleEtLeDetailParJureApparaissent() throws Exception {
        toutNoter(annuaire);

        lire(brahim).andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres", hasSize(1)))
                .andExpect(jsonPath("$.filieres[0].criteres[*].ponderation", contains(30, 40, 20, 10)))
                .andExpect(jsonPath(ANNUAIRE + ".projet").value("Annuaire"))
                .andExpect(jsonPath(ANNUAIRE + ".etudiants", contains("Abdel Mahamat")))
                .andExpect(jsonPath(ANNUAIRE + ".notesSaisies").value(12))
                .andExpect(jsonPath(ANNUAIRE + ".notesAttendues").value(12))
                .andExpect(jsonPath(ANNUAIRE + ".vousSiegez").value(false))
                .andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(13.69))
                .andExpect(jsonPath(ANNUAIRE + ".jury[*].nom",
                        contains("Kaltouma Djibrine", "Mariam Moussa", "Idriss Saleh")))
                .andExpect(jsonPath(ANNUAIRE + ".jury[*].moyenne", contains(13.775, 12.925, 14.375)))
                .andExpect(jsonPath(ANNUAIRE + ".jury[0].notes", contains(14.5, 12.25, 16.0, 13.25)));
    }

    @Test
    void ilManqueUneNoteDoncNiNoteFinaleNiDetailMaisLAvancementNommeLeJure() throws Exception {
        toutNoter(annuaire);
        jdbc.update("delete from note where valeur = 11.25");

        String corps = lire(brahim).andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(nullValue()))
                .andExpect(jsonPath(ANNUAIRE + ".notesSaisies").value(11))
                .andExpect(jsonPath(ANNUAIRE + ".commencee").value(true))
                .andExpect(jsonPath(ANNUAIRE + ".jury[*].notesSaisies", contains(4, 3, 4)))
                .andExpect(jsonPath(ANNUAIRE + ".jury[*].notes", contains(nullValue(), nullValue(), nullValue())))
                .andExpect(jsonPath(ANNUAIRE + ".jury[*].moyenne", contains(nullValue(), nullValue(), nullValue())))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("14.5", "13.775");
    }

    /** Correction A : le responsable qui siège ne reçoit jamais les notes des autres, même complètes. */
    @Test
    void unResponsableJureNeRecoitQueSesPropresNotes() throws Exception {
        noter(capteurs, brahim, "10", "11", null, null);
        lire(brahim).andExpect(jsonPath(CAPTEURS + ".vousSiegez").value(true))
                .andExpect(jsonPath(CAPTEURS + ".noteFinale").value(nullValue()))
                .andExpect(jsonPath(CAPTEURS + ".jury[0].notes",
                        contains(is("10"), is("11"), nullValue(), nullValue())));

        jdbc.update("delete from note");
        noter(capteurs, brahim, "10", "10", "10", "10");
        noter(capteurs, mariam, "17.25", "17.25", "17.25", "17.25");
        noter(capteurs, idriss, "18.5", "18.5", "18.5", "18.5");
        String corps = lire(brahim).andExpect(jsonPath(CAPTEURS + ".noteFinale").value(15.25))
                .andExpect(jsonPath(CAPTEURS + ".notesSaisies").value(12))
                .andExpect(jsonPath(CAPTEURS + ".jury[*].vous", contains(true, false, false)))
                .andExpect(jsonPath(CAPTEURS + ".jury[0].moyenne").value(is("10")))
                .andExpect(jsonPath(CAPTEURS + ".jury[1].notes").value(nullValue()))
                .andExpect(jsonPath(CAPTEURS + ".jury[2].notes").value(nullValue()))
                .andExpect(jsonPath(CAPTEURS + ".jury[1].moyenne").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("17.25", "18.5");
        // L'administrateur, qui ne siège pas, voit le détail de la même soutenance.
        lire(admin).andExpect(jsonPath("$.filieres[1].soutenances[1].jury[1].notes[0]").value(17.25));
    }

    @Test
    void uneNoteModifieePuisEffaceeChangeLeResultatALaLectureSuivante() throws Exception {
        toutNoter(annuaire);
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(13.69));

        Long rapport = grille.getCriteres().getFirst().getId();
        enregistrer(rapport, "20", "14.5");
        // Le rapport du président passe de 14,5 à 20 : (41,075 + 1,65) / 3 = 14,241666…
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(14.24));

        enregistrer(rapport, "null", "20");
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(nullValue()))
                .andExpect(jsonPath(ANNUAIRE + ".notesSaisies").value(11));
    }

    @Test
    void sansGrilleSansPlanningPublieOuAvantLHeureLaPageLeDitSansErreur() throws Exception {
        // IG : ni planning ni grille.
        lire(haoua).andExpect(status().isOk()).andExpect(jsonPath("$.filieres[0].publie").value(false))
                .andExpect(jsonPath("$.filieres[0].grille").value(false))
                .andExpect(jsonPath("$.filieres[0].soutenances", empty()));

        heure(LocalTime.of(7, 59));
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".commencee").value(false))
                .andExpect(jsonPath(ANNUAIRE + ".notesSaisies").value(0));

        jdbc.update("update planning set publie_le = null, publie_par_id = null");
        lire(brahim).andExpect(status().isOk()).andExpect(jsonPath("$.filieres[0].publie").value(false))
                .andExpect(jsonPath("$.filieres[0].grille").value(true))
                .andExpect(jsonPath("$.filieres[0].soutenances", empty()));

        jdbc.update("delete from critere");
        jdbc.update("delete from grille_evaluation");
        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ?", brahim.getId());
        lire(brahim).andExpect(status().isOk()).andExpect(jsonPath("$.filieres[0].publie").value(true))
                .andExpect(jsonPath("$.filieres[0].grille").value(false))
                .andExpect(jsonPath("$.filieres[0].soutenances", empty()));

        jdbc.update("update annee_universitaire set active = null");
        lire(brahim).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Aucune année universitaire n'est active."));
    }

    @Test
    void personneDAutreNeVoitLesResultats() throws Exception {
        toutNoter(annuaire);
        // Un juré, l'encadrant externe et l'étudiant n'ont pas la page ; un responsable, seulement sa filière.
        for (Utilisateur u : List.of(kaltouma, nour, abdel)) {
            lire(u).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        String corps = lire(haoua).andExpect(jsonPath("$.filieres[*].code", contains("IG")))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("Annuaire", "13.69");
        lire(admin).andExpect(jsonPath("$.filieres[*].code", contains("IG", "RT")))
                .andExpect(jsonPath("$.filieres[1].soutenances[0].noteFinale").value(13.69));
    }

    @Test
    void leNombreDeRequetesNeDependPasDuNombreDeSoutenances() throws Exception {
        toutNoter(annuaire);
        long petit = requetes();
        for (int i = 0; i < 10; i++) {
            Utilisateur president = compte("President" + i, "Essai", Role.ENSEIGNANT);
            Utilisateur rapporteur = compte("Rapporteur" + i, "Essai", Role.ENSEIGNANT);
            Utilisateur encadrant = compte("Encadrant" + i, "Essai", Role.ENSEIGNANT);
            toutNoter(PlanningsEssai.ajouter(em, annuaire,
                    projet("Projet " + i, encadrant, compte("Etudiant" + i, "Essai", Role.ETUDIANT)),
                    Map.of(RoleJury.PRESIDENT, president, RoleJury.RAPPORTEUR, rapporteur, RoleJury.ENCADRANT,
                            encadrant)));
        }
        assertThat(requetes()).isEqualTo(petit).isLessThan(20);
        lire(brahim).andExpect(jsonPath("$.filieres[0].soutenances", hasSize(12)));
    }

    @Test
    void leProcesVerbalReprendLaNoteDeLaPageSansLesNotesDesJures() throws Exception {
        toutNoter(annuaire);

        byte[] pdf = procesVerbal(brahim, annuaire).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string("Content-Disposition", containsString("proces-verbal-RT-"
                        + annee.getLibelle() + "-soutenance-" + annuaire + ".pdf")))
                .andReturn().getResponse().getContentAsByteArray();

        List<String> pages = pages(pdf);
        assertThat(pages).hasSize(1);
        assertThat(pages.getFirst()).contains("Institut National Supérieur des Sciences et Techniques d'Abéché",
                "Modèle provisoire", "Projet – notes non validées", "Procès-verbal de soutenance",
                annee.getLibelle(), "RT – Réseaux et télécommunications", "Annuaire", "Étudiant(e) Abdel Mahamat",
                jour.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)),
                "de 8 h 00 à 9 h 00", "Salle", "Président Kaltouma Djibrine", "Rapporteur Mariam Moussa",
                "Encadrant Idriss Saleh", "Signature", "Note finale : 13,69 / 20",
                "édité le " + Formats.date(jour) + " à 8 h 30", "page 1 sur 1")
                // Ni les notes de chacun, ni leurs moyennes, ni adresse, ni mention.
                .doesNotContain("14,5", "13,775", "12,925", "14,375", "Rapport ", "@", "Bien", "Passable");
        assertThat(images(pdf)).isPositive();
    }

    @Test
    void leProcesVerbalDUnBinomeAuTitreTresLongTientSurUnePage() throws Exception {
        String titre = "Conception et déploiement d'une plateforme de supervision des réseaux de capteurs ".repeat(3)
                .substring(0, 200).strip();
        Groupe binome = GroupesEssai.binome(annee, rt, compte("Ali", "Fatimé", Role.ETUDIANT),
                compte("Adoum", "Moussa", Role.ETUDIANT));
        Utilisateur hassan = compte("Tahir", "Hassan", Role.ENSEIGNANT);
        Long id = PlanningsEssai.ajouter(em, annuaire, projet(titre, nour, binome),
                Map.of(RoleJury.PRESIDENT, kaltouma, RoleJury.RAPPORTEUR, mariam, RoleJury.EXAMINATEUR, hassan));
        toutNoter(id);

        List<String> pages = pages(contenu(procesVerbal(admin, id)));

        assertThat(pages).hasSize(1);
        assertThat(pages.getFirst()).contains(titre, "Étudiants Fatimé Ali Moussa Adoum", "Examinateur Hassan Tahir",
                "Note finale : 13,69 / 20").doesNotContain("Nour");
    }

    /** Correction A : le PDF du responsable qui siège ne lui apprend rien de plus que la page. */
    @Test
    void leProcesVerbalSuitLaNoteEtDisparaitAvecElle() throws Exception {
        toutNoter(annuaire);
        assertThat(pages(contenu(procesVerbal(brahim, annuaire))).getFirst()).contains("13,69");

        Long rapport = grille.getCriteres().getFirst().getId();
        enregistrer(rapport, "20", "14.5");
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(14.24));
        assertThat(pages(contenu(procesVerbal(brahim, annuaire))).getFirst()).contains("Note finale : 14,24 / 20")
                .doesNotContain("13,69");

        enregistrer(rapport, "null", "20");
        procesVerbal(brahim, annuaire).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le procès-verbal n'est pas disponible : il n'y a pas encore de "
                        + "note finale (11 sur 12 notes saisies). Tous les membres du jury doivent avoir noté tous les "
                        + "critères."));

        noter(capteurs, brahim, "10", "10", "10", "10");
        noter(capteurs, mariam, "17.25", "17.25", "17.25", "17.25");
        noter(capteurs, idriss, "18.5", "18.5", "18.5", "18.5");
        assertThat(pages(contenu(procesVerbal(brahim, capteurs))).getFirst()).contains("Note finale : 15,25 / 20")
                .doesNotContain("17,25", "18,5");
    }

    @Test
    void sansGrilleOuSansPlanningPublieLeProcesVerbalEstRefuse() throws Exception {
        jdbc.update("delete from critere");
        jdbc.update("delete from grille_evaluation");
        procesVerbal(brahim, annuaire).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Le procès-verbal n'est pas disponible : la filière n'a pas de grille d'évaluation."));

        jdbc.update("update planning set publie_le = null, publie_par_id = null");
        procesVerbal(brahim, annuaire).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Le procès-verbal n'est pas disponible : le planning de la soutenance n'est pas publié pour l'année "
                        + "active."));

        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ?", brahim.getId());
        jdbc.update("update annee_universitaire set active = null");
        procesVerbal(brahim, annuaire).andExpect(status().isConflict());
    }

    @Test
    void seulsLeResponsableDeLaFiliereEtLAdministrateurOntLeProcesVerbal() throws Exception {
        toutNoter(annuaire);
        procesVerbal(brahim, annuaire).andExpect(status().isOk());
        procesVerbal(admin, annuaire).andExpect(status().isOk());
        for (Utilisateur u : List.of(kaltouma, nour, abdel)) {
            procesVerbal(u, annuaire).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/soutenances/" + annuaire + "/proces-verbal")).andExpect(status().isUnauthorized());
        // Une autre filière et une soutenance inconnue : la même réponse, pour ne rien révéler.
        String message = "Cette soutenance n'existe pas, ou elle n'est pas dans vos filières.";
        procesVerbal(haoua, annuaire).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(message));
        procesVerbal(brahim, 999_999L).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value(message));
    }

    @Test
    void laValidationFigeLaNoteLaSaisieEtLaMentionDuProcesVerbal() throws Exception {
        toutNoter(annuaire);
        valider(brahim, annuaire, 0).andExpect(status().isOk())
                .andExpect(jsonPath("$.noteFinale").value(13.69))
                .andExpect(jsonPath("$.validation.valideePar").value("Brahim Oumar"))
                .andExpect(jsonPath("$.validation.valideeLe").value(horloge.instant().toString()))
                .andExpect(jsonPath("$.annulations", empty()));

        String quand = Formats.dateHeure(horloge.instant());
        Long rapport = grille.getCriteres().getFirst().getId();
        saisir(kaltouma, rapport, "20", "14.5").andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Les notes de cette soutenance ont été validées le " + quand
                        + " : elles ne se modifient plus. Votre saisie n'a pas été enregistrée."));
        mesNotes(kaltouma).andExpect(jsonPath("$.valideeLe").value(horloge.instant().toString()))
                .andExpect(jsonPath("$.criteres[0].note").value(14.5));

        assertThat(pages(contenu(procesVerbal(brahim, annuaire))).getFirst()).contains("Modèle provisoire",
                "Note finale : 13,69 / 20").doesNotContain("notes non validées");
        valider(admin, annuaire, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Les notes de cette soutenance sont déjà validées, depuis le " + quand + "."));
    }

    /** Une note changée directement en base donne le même effet qu'une nouvelle formule de calcul. */
    @Test
    void laNoteValideeNeSeRecalculePlus() throws Exception {
        toutNoter(annuaire);
        valider(brahim, annuaire, 0).andExpect(status().isOk());
        jdbc.update("update note set valeur = 0");

        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".noteFinale").value(13.69));
        assertThat(pages(contenu(procesVerbal(brahim, annuaire))).getFirst()).contains("Note finale : 13,69 / 20");
    }

    @Test
    void lAnnulationRouvreLaSaisieEtGardeLaTraceSansJournaliserLeMotif(CapturedOutput journal) throws Exception {
        toutNoter(annuaire);
        valider(brahim, annuaire, 0);
        Long premiere = validation(annuaire);
        heure(LocalTime.of(9, 15));
        annuler(admin, annuaire, premiere, "  " + MOTIF + " ").andExpect(status().isOk())
                .andExpect(jsonPath("$.validation").value(nullValue()))
                .andExpect(jsonPath("$.noteFinale").value(13.69))
                .andExpect(jsonPath("$.annulations", hasSize(1)))
                .andExpect(jsonPath("$.annulations[0].noteFinale").value(13.69))
                .andExpect(jsonPath("$.annulations[0].valideePar").value("Brahim Oumar"))
                .andExpect(jsonPath("$.annulations[0].annuleePar").value("Fictif Admin"))
                .andExpect(jsonPath("$.annulations[0].annuleeLe").value(horloge.instant().toString()))
                .andExpect(jsonPath("$.annulations[0].motif").value(MOTIF));
        assertThat(journal.getAll()).contains("Validation des notes de la soutenance " + annuaire + " annulée")
                .doesNotContain(MOTIF);

        assertThat(pages(contenu(procesVerbal(brahim, annuaire))).getFirst())
                .contains("Modèle provisoire", "Projet – notes non validées");
        annuler(admin, annuaire, premiere, MOTIF).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Cette validation a déjà été annulée depuis votre affichage : rien n'a changé."));

        // La saisie reprend, puis une seconde validation fige la nouvelle note ; la première reste lisible.
        mesNotes(kaltouma).andExpect(jsonPath("$.valideeLe").value(nullValue()));
        enregistrer(grille.getCriteres().getFirst().getId(), "20", "14.5");
        valider(brahim, annuaire, 1).andExpect(status().isOk()).andExpect(jsonPath("$.noteFinale").value(14.24))
                .andExpect(jsonPath("$.annulations[0].noteFinale").value(13.69));
        // L'ancienne validation, affichée ailleurs, n'annule pas la nouvelle.
        annuler(brahim, annuaire, premiere, MOTIF).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("select count(*) from validation_notes where active", Long.class)).isOne();
        // Ni un juré ni un autre non-décideur ne lit le motif.
        assertThat(mesNotes(kaltouma).andReturn().getResponse().getContentAsString()).doesNotContain(MOTIF);
    }

    @Test
    void laValidationEstRefuseeSiUneNoteManqueOuAChange() throws Exception {
        toutNoter(annuaire);
        Long rapport = grille.getCriteres().getFirst().getId();
        // Rien ne change, donc le compteur ne bouge pas : la page affichée reste valable.
        enregistrer(rapport, "14.50", "14.5");
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".versionNotes").value(0));

        enregistrer(rapport, "20", "14.5");
        valider(brahim, annuaire, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Une note a changé depuis votre affichage : rien n'a été validé. Vérifiez la note finale avant "
                        + "de valider."));

        enregistrer(rapport, "null", "20");
        lire(brahim).andExpect(jsonPath(ANNUAIRE + ".versionNotes").value(2));
        valider(brahim, annuaire, 2).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Validation impossible : il n'y a pas encore de note finale (11 sur 12 notes saisies)."));
        assertThat(jdbc.queryForObject("select count(*) from validation_notes", Long.class)).isZero();
    }

    /** Le responsable juré ne valide ni n'annule, et n'apprend rien de plus à aucun moment. */
    @Test
    void leResponsableJureNeDecidePasEtNeRecoitJamaisLeDetail() throws Exception {
        noter(capteurs, brahim, "10", "10", "10", "10");
        noter(capteurs, mariam, "17.25", "17.25", "17.25", "17.25");
        noter(capteurs, idriss, "18.5", "18.5", "18.5", "18.5");
        String refus = "Vous faites partie de ce jury : une autre personne doit valider les notes de cette soutenance "
                + "ou annuler leur validation.";
        valider(brahim, capteurs, 0).andExpect(status().isForbidden()).andExpect(jsonPath("$.detail").value(refus));
        seulesSesNotes(nullValue());
        lire(brahim).andExpect(jsonPath(CAPTEURS + ".quiValide").value("Un administrateur doit la valider."))
                .andExpect(jsonPath(ANNUAIRE + ".quiValide").value(nullValue()));

        valider(admin, capteurs, 0).andExpect(status().isOk()).andExpect(jsonPath("$.jury[1].notes[0]").value(17.25));
        seulesSesNotes(notNullValue());
        annuler(brahim, capteurs, validation(capteurs), MOTIF).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(refus));

        annuler(admin, capteurs, validation(capteurs), MOTIF).andExpect(status().isOk());
        seulesSesNotes(nullValue());
        // Le motif peut citer les notes des autres : il ne le reçoit pas non plus.
        String corps = lire(brahim).andExpect(jsonPath(CAPTEURS + ".annulations", hasSize(1)))
                .andExpect(jsonPath(CAPTEURS + ".annulations[0].motif").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain(MOTIF);
    }

    /** Précision A : la règle regarde le jury, pas le rôle. */
    @Test
    void unJureDevenuAdministrateurNeValidePasSaSoutenance() throws Exception {
        noter(capteurs, brahim, "10", "10", "10", "10");
        noter(capteurs, mariam, "17.25", "17.25", "17.25", "17.25");
        noter(capteurs, idriss, "18.5", "18.5", "18.5", "18.5");
        jdbc.update("update utilisateur set role = 'ADMINISTRATEUR' where id = ?", mariam.getId());
        em.clear();
        mariam = em.find(Utilisateur.class, mariam.getId());

        valider(mariam, capteurs, 0).andExpect(status().isForbidden());
        // Un autre administrateur existe ; puis Mariam reste seule.
        quiValide(CAPTEURS).value("Un autre administrateur doit la valider.");
        jdbc.update("update utilisateur set actif = false where role = 'ADMINISTRATEUR' and id <> ?", mariam.getId());
        quiValide(CAPTEURS).value("Un autre administrateur, qui ne siège pas dans ce jury, doit la valider : aucun "
                + "compte actif ne le permet pour l'instant.");
        // Le responsable de RT ne siège pas pour « Annuaire » : lui peut valider.
        quiValide(ANNUAIRE).value("Le responsable de la filière doit la valider.");
        jdbc.update("update utilisateur set actif = true where id = ?", admin.getId());
        quiValide(ANNUAIRE).value("Le responsable de la filière ou un autre administrateur doit la valider.");
        valider(admin, capteurs, 0).andExpect(status().isOk());
    }

    @Test
    void lesDroitsLeMotifEtLePlanningSontControles() throws Exception {
        toutNoter(annuaire);
        for (Utilisateur u : List.of(kaltouma, nour, abdel)) {
            valider(u, annuaire, 0).andExpect(status().isForbidden());
            annuler(u, annuaire, 1L, MOTIF).andExpect(status().isForbidden());
        }
        valider(haoua, annuaire, 0).andExpect(status().isNotFound());
        valider(brahim, 999_999L, 0).andExpect(status().isNotFound());

        valider(brahim, annuaire, 0).andExpect(status().isOk());
        for (String motif : List.of("Court", "x".repeat(501))) {
            annuler(brahim, annuaire, validation(annuaire), motif).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Le motif de l'annulation doit compter de 10 à 500 "
                            + "caractères (il en compte " + motif.length() + ")."));
        }
        annuler(haoua, annuaire, validation(annuaire), MOTIF).andExpect(status().isNotFound());

        jdbc.update("update annee_universitaire set active = null");
        annuler(brahim, annuaire, validation(annuaire), MOTIF).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le planning de cette soutenance n'est pas publié pour l'année "
                        + "active : ses notes ne se valident pas."));
    }

    /** Brahim relit la page et le PDF : ses notes et la note finale, jamais 17,25 ni 18,5. */
    private void seulesSesNotes(Matcher<Object> validation) throws Exception {
        String corps = lire(brahim).andExpect(jsonPath(CAPTEURS + ".validation").value(validation))
                .andExpect(jsonPath(CAPTEURS + ".noteFinale").value(15.25))
                .andExpect(jsonPath(CAPTEURS + ".jury[0].notes[0]").value(is("10")))
                .andExpect(jsonPath(CAPTEURS + ".jury[1].notes").value(nullValue()))
                .andExpect(jsonPath(CAPTEURS + ".jury[2].moyenne").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(corps).doesNotContain("17.25", "18.5");
        assertThat(pages(contenu(procesVerbal(brahim, capteurs))).getFirst()).doesNotContain("17,25", "18,5");
    }

    /** Ce que lit Mariam, administratrice ; la filière RT vient après IG. */
    private AttenteJson quiValide(String soutenance) throws Exception {
        ResultActions reponse = lire(mariam);
        return attendu -> reponse.andExpect(jsonPath(soutenance.replace("filieres[0]", "filieres[1]") + ".quiValide")
                .value(attendu));
    }

    private interface AttenteJson {
        void value(String attendu) throws Exception;
    }

    private Long validation(Long soutenance) {
        em.flush();
        return jdbc.queryForObject("select id from validation_notes where active and soutenance_id = ?", Long.class,
                soutenance);
    }

    private ResultActions valider(Utilisateur u, Long soutenance, long versionNotes) throws Exception {
        return poster(u, soutenance, "", "{\"versionNotes\":" + versionNotes + "}");
    }

    private ResultActions annuler(Utilisateur u, Long soutenance, Long validation, String motif) throws Exception {
        return poster(u, soutenance, "/annulation", "{\"validationId\":" + validation + ",\"motif\":\"" + motif
                + "\"}");
    }

    private ResultActions poster(Utilisateur u, Long soutenance, String suite, String corps) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(post("/api/soutenances/" + soutenance + "/validation" + suite).with(en(u))
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private ResultActions mesNotes(Utilisateur u) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get("/api/soutenances/" + annuaire + "/mes-notes").with(en(u)));
    }

    private ResultActions procesVerbal(Utilisateur u, Long soutenance) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get("/api/soutenances/" + soutenance + "/proces-verbal").with(en(u)));
    }

    private static byte[] contenu(ResultActions reponse) throws Exception {
        return reponse.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    /** Le texte de chaque page, sur une seule ligne. */
    private static List<String> pages(byte[] pdf) throws IOException {
        try (PdfReader lecteur = new PdfReader(pdf)) {
            PdfTextExtractor extracteur = new PdfTextExtractor(lecteur);
            List<String> pages = new ArrayList<>();
            for (int p = 1; p <= lecteur.getNumberOfPages(); p++) {
                pages.add(extracteur.getTextFromPage(p).replaceAll("\\s+", " "));
            }
            return pages;
        }
    }

    private static int images(byte[] pdf) throws IOException {
        try (PdfReader lecteur = new PdfReader(pdf)) {
            return lecteur.getPageN(1).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.XOBJECT).size();
        }
    }

    /** Les notes de l'exemple calculé à la main : moyennes 13,775, 12,925 et 14,375. */
    private void toutNoter(Long soutenance) {
        List<Utilisateur> jury = em.find(Soutenance.class, soutenance).getMembres().stream()
                .sorted(Comparator.comparing(MembreJury::getRole)).map(MembreJury::getUtilisateur).toList();
        noter(soutenance, jury.get(0), "14.5", "12.25", "16", "13.25");
        noter(soutenance, jury.get(1), "12", "13.5", "14", "11.25");
        noter(soutenance, jury.get(2), "15.25", "14", "15", "12");
    }

    private void noter(Long soutenance, Utilisateur jure, String... valeurs) {
        MembreJury membre = em.createQuery("select m from MembreJury m where m.soutenance.id = :s"
                + " and m.utilisateur.id = :u", MembreJury.class).setParameter("s", soutenance)
                .setParameter("u", jure.getId()).getSingleResult();
        List<Critere> criteres = em.find(GrilleEvaluation.class, grille.getId()).getCriteres();
        for (int i = 0; i < valeurs.length; i++) {
            if (valeurs[i] != null) {
                garder(new Note(membre, criteres.get(i), new BigDecimal(valeurs[i]), horloge.instant()));
            }
        }
        em.flush();
    }

    private void enregistrer(Long critere, String valeur, String precedente) throws Exception {
        saisir(kaltouma, critere, valeur, precedente).andExpect(status().isOk());
    }

    private ResultActions saisir(Utilisateur u, Long critere, String valeur, String precedente) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(put("/api/soutenances/" + annuaire + "/mes-notes").with(en(u))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"versionGrille\":" + grille.getVersion() + ",\"notes\":[{\"critereId\":" + critere
                        + ",\"valeur\":" + valeur + ",\"precedente\":" + precedente + "}]}"));
    }

    private ResultActions lire(Utilisateur u) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get(URL).with(en(u)));
    }

    private long requetes() throws Exception {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        em.flush();
        stats.setStatisticsEnabled(true);
        stats.clear();
        lire(brahim).andExpect(status().isOk());
        long n = stats.getPrepareStatementCount();
        stats.setStatisticsEnabled(false);
        return n;
    }

    /** Une note lue dans le JSON, qu'elle y soit écrite 10, 10.0 ou 10.00. */
    private static Matcher<Object> is(String attendue) {
        return new CustomMatcher<>(attendue) {
            @Override
            public boolean matches(Object lue) {
                return lue instanceof Number n && n.doubleValue() == Double.parseDouble(attendue);
            }
        };
    }

    private void heure(LocalTime heure) {
        when(horloge.instant()).thenReturn(jour.atTime(heure).atZone(Fuseau.TCHAD).toInstant());
    }

    private Projet projet(String titre, Utilisateur encadrant, Utilisateur etudiant) {
        return projet(titre, encadrant, new Groupe(annee, rt, etudiant));
    }

    private Projet projet(String titre, Utilisateur encadrant, Groupe groupe) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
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

    private static RequestPostProcessor en(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()).claim("role", u.getRole().name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
