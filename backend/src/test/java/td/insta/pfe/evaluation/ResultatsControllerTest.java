package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.hamcrest.CustomMatcher;
import org.hamcrest.Matcher;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
 * US-51 : avancement, note finale et détail par juré. Brahim est responsable de RT : il ne siège pas pour
 * « Annuaire », mais préside « Capteurs ». Haoua est responsable d'IG.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResultatsControllerTest {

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
        em.clear();
        mockMvc.perform(put("/api/soutenances/" + annuaire + "/mes-notes").with(en(kaltouma))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"versionGrille\":" + grille.getVersion() + ",\"notes\":[{\"critereId\":" + critere
                        + ",\"valeur\":" + valeur + ",\"precedente\":" + precedente + "}]}"))
                .andExpect(status().isOk());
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
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(brahim);
        return garder(new Projet(garder(new Groupe(annee, rt, etudiant)), garder(s)));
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
