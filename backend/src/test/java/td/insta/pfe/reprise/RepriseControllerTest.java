package td.insta.pfe.reprise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.BinomeService.InvitationCaduque;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.binome.Invitation;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.livrable.Format;
import td.insta.pfe.livrable.Livrable;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.reprise.EvenementsReprise.AvisReprise;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.CalendrierVoeux;

/**
 * US-80 : le responsable reprend dans l'année active un projet non soutenu. Le projet garde son sujet et
 * son encadrant, sans vœux ; l'ancienne année ne change pas. « Déjà soutenu » veut dire résultats publiés.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class RepriseControllerTest {

    private static final String REPRISES = "/api/reprises";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private ApplicationEvents evenements;

    private Utilisateur brahim;
    private Utilisateur admin;
    private Utilisateur idriss;
    private Utilisateur kaltouma;
    private Utilisateur abdel;
    private Utilisateur fatime;
    private Utilisateur hawa;
    private Utilisateur moussa;
    private Departement gi;
    private Filiere rt;
    private Filiere ig;
    private AnneeUniversitaire ancienne;
    private AnneeUniversitaire active;
    private Projet capteurs;

    @BeforeEach
    void preparer() {
        brahim = compte("Oumar", "Brahim", Role.RESPONSABLE);
        admin = compte("Admin", "Fictif", Role.ADMINISTRATEUR);
        gi = garder(new Departement("GI", "Génie informatique"));
        idriss = enseignant("Saleh", "Idriss", 1);
        kaltouma = enseignant("Djibrine", "Kaltouma", 1);
        rt = garder(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, brahim));
        ig = garder(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, null));
        abdel = etudiant("Mahamat", "Abdel");
        fatime = etudiant("Ali", "Fatimé");
        hawa = etudiant("Ahmat", "Hawa");
        moussa = etudiant("Hassan", "Moussa");
        ancienne = annee("2081-2082", -400);
        active = annee("2082-2083", -30);
        AnneesArchivees.rendreActive(em, jdbc, active, true);
        capteurs = projet(ancienne, "Capteurs", idriss, abdel, fatime);
    }

    // ---------- Le parcours normal ----------

    @Test
    void leProjetReprisGardeSonSujetEtSonEncadrantEtLAncienneAnneeNeChangePas() throws Exception {
        AnneesArchivees.archiver(em, jdbc, ancienne, admin);
        Map<String, List<Map<String, Object>>> avant = contenuDe(ancienne);

        appeler(brahim, get(REPRISES)).andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value("2082-2083"))
                .andExpect(jsonPath("$.aReprendre", hasSize(1)))
                .andExpect(jsonPath("$.aReprendre[0].titre").value("Capteurs"))
                .andExpect(jsonPath("$.aReprendre[0].etudiants", contains("Abdel Mahamat", "Fatimé Ali")))
                .andExpect(jsonPath("$.aReprendre[0].refus", nullValue()))
                .andExpect(jsonPath("$.repris", empty()));
        reprendre(capteurs, null, List.of(), abdel, fatime).andExpect(status().isOk())
                .andExpect(jsonPath("$.aReprendre", empty()))
                .andExpect(jsonPath("$.repris[0].titre").value("Capteurs"))
                .andExpect(jsonPath("$.repris[0].encadrant").value("Idriss Saleh"))
                .andExpect(jsonPath("$.repris[0].auteurOrigine", nullValue()))
                .andExpect(jsonPath("$.repris[0].anneeOrigine").value("2081-2082"))
                .andExpect(jsonPath("$.repris[0].reprisPar").value("Brahim Oumar"))
                .andExpect(jsonPath("$.repris[0].nonAnnulable", nullValue()));

        Projet nouveau = projetDe(abdel, active);
        assertThat(nouveau.getOrigine().getId()).isEqualTo(capteurs.getId());
        assertThat(nouveau.getGroupe().getMembres()).hasSize(2);
        assertThat(nouveau.getEncadrant().getId()).isEqualTo(idriss.getId());
        assertThat(nouveau.getSujet().getNbEtudiants()).isEqualTo(2);
        assertThat(nouveau.getSujet().getTechnologies()).containsExactly("Linux");
        assertThat(contenuDe(ancienne)).isEqualTo(avant);

        assertThat(evenements.stream(AvisReprise.class).map(a -> a.email() + " " + a.encadrant() + " " + a.etudiants()))
                .containsExactlyInAnyOrder("abdel.mahamat@insta.example false Fatimé Ali",
                        "fatimé.ali@insta.example false Abdel Mahamat",
                        "idriss.saleh@insta.example true Abdel Mahamat et Fatimé Ali");
        assertThat(jdbc.queryForObject("select count(*) from notification where titre like 'Projet de PFE repris%'",
                Long.class)).isEqualTo(3);
        assertThat(journal()).containsExactly(
                "PROJET_REPRIS | RT | Abdel Mahamat et Fatimé Ali | « Capteurs », projet de 2081-2082.");
    }

    @Test
    void lesDeuxEtudiantsDUnBinomeSontReprisSeparement() throws Exception {
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk())
                .andExpect(jsonPath("$.aReprendre[0].etudiants", contains("Fatimé Ali")))
                .andExpect(jsonPath("$.repris[0].etudiants", contains("Abdel Mahamat")));
        assertThat(projetDe(abdel, active).getSujet().getNbEtudiants()).isEqualTo(1);
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat a déjà repris ce projet."));

        // L'encadrant n'a qu'une place, prise par la première reprise : elle compte une fois, pas deux.
        String code = "CAPACITE:" + idriss.getId() + ":1";
        preparer(capteurs).andExpect(jsonPath("$.encadrants[0].encadres").value(1))
                .andExpect(jsonPath("$.encadrants[0].confirmation.code").value(code));
        reprendre(capteurs, null, List.of(), fatime).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("encadre déjà 1 projet pour une capacité de 1")));
        reprendre(capteurs, null, List.of(code), fatime).andExpect(status().isOk())
                .andExpect(jsonPath("$.aReprendre", empty())).andExpect(jsonPath("$.repris", hasSize(2)));
        assertThat(projetDe(fatime, active).getId()).isNotEqualTo(projetDe(abdel, active).getId());
    }

    @Test
    void uneDeuxiemeRepriseUnAnPlusTardPartDuProjetLePlusRecent() throws Exception {
        idrissSansLimite();
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());
        Projet deuxieme = projetDe(abdel, active);
        AnneeUniversitaire suivante = annee("2083-2084", -5);
        AnneesArchivees.rendreActive(em, jdbc, active, false);
        AnneesArchivees.rendreActive(em, jdbc, suivante, true);

        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre", hasSize(2)))
                .andExpect(jsonPath("$.aReprendre[0].annee").value("2082-2083"))
                .andExpect(jsonPath("$.aReprendre[0].etudiants", contains("Abdel Mahamat")))
                .andExpect(jsonPath("$.aReprendre[1].annee").value("2081-2082"))
                .andExpect(jsonPath("$.aReprendre[1].etudiants", contains("Fatimé Ali")));
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat a un projet plus récent, de 2082-2083."));
        reprendre(deuxieme, null, List.of(), abdel).andExpect(status().isOk());
        assertThat(projetDe(abdel, suivante).getOrigine().getId()).isEqualTo(deuxieme.getId());
    }

    // ---------- Déjà soutenu ? ----------

    @Test
    void desResultatsPubliesEmpechentLaReprise() throws Exception {
        Long soutenance = soutenance(true);
        noter(soutenance);
        jdbc.update("insert into validation_notes (soutenance_id, note_finale, validee_le, validee_par_id, active,"
                + " publiee_le, publiee_par_id) values (?, 12, current_timestamp, ?, true, current_timestamp, ?)",
                soutenance, admin.getId(), admin.getId());
        AnneesArchivees.archiver(em, jdbc, ancienne, admin);
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre", empty()));
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Les résultats de ce projet sont publiés : il est déjà soutenu."));
    }

    @Test
    void uneSeuleNoteBloqueTantQueLAnneeNEstPasArchiveePuisDemandeUneConfirmation() throws Exception {
        noter(soutenance(true));
        reprendre(capteurs, null, List.of("SANS_NOTE", "NOTES_SANS_RESULTAT"), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("terminez l'évaluation, ou demandez")));

        AnneesArchivees.archiver(em, jdbc, ancienne, admin);
        Map<String, List<Map<String, Object>>> avant = contenuDe(ancienne);
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("aucun résultat n'a été publié")));
        reprendre(capteurs, null, List.of("NOTES_SANS_RESULTAT"), abdel).andExpect(status().isOk());
        assertThat(contenuDe(ancienne)).isEqualTo(avant);
        assertThat(journal()).noneMatch(l -> l.contains("note") || l.contains("12"));
    }

    @Test
    void uneSoutenancePasseeSansNoteDemandeUneConfirmation() throws Exception {
        soutenance(true);
        preparer(capteurs).andExpect(jsonPath("$.refus", nullValue()))
                .andExpect(jsonPath("$.confirmations[0].code").value("SANS_NOTE"));
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("À confirmer avant de reprendre ce projet : ")));
        reprendre(capteurs, null, List.of("SANS_NOTE"), abdel).andExpect(status().isOk());
    }

    @Test
    void unBrouillonDePlanningNeComptePasMaisUneSoutenanceAVenirBloque() throws Exception {
        AnneeUniversitaire recente = annee("2080-2081", -35);
        Projet autre = projet(recente, "Paie", idriss, hawa);
        PlanningsEssai.uneSoutenance(em, rt, recente, em.find(Projet.class, autre.getId()), admin, false);
        preparer(autre).andExpect(jsonPath("$.refus", nullValue())).andExpect(jsonPath("$.confirmations", empty()));
        jdbc.update("update soutenance set statut = 'PLANIFIEE'");
        jdbc.update("update creneau set jour = ?", Fuseau.aujourdhui().plusDays(3));
        reprendre(autre, null, List.of("SANS_NOTE"), hawa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("La soutenance de ce projet est encore prévue le ")));
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre[?(@.titre == 'Paie')].refus",
                hasItem(startsWith("La soutenance de ce projet est encore prévue le "))));
    }

    // ---------- L'étudiant ----------

    @Test
    void leGroupeSeulDeCetteAnneeEstSupprimeAvecSesVoeuxEtSesInvitations() throws Exception {
        Long stock = valide("Stock", kaltouma);
        voeux(stock);
        appeler(abdel, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isOk());
        appeler(abdel, json(post("/api/binome/invitation"), "{\"etudiantId\":" + hawa.getId() + "}"))
                .andExpect(status().isOk());
        appeler(moussa, json(post("/api/binome/invitation"), "{\"etudiantId\":" + abdel.getId() + "}"))
                .andExpect(status().isOk());

        String code = "PERTES:" + abdel.getId() + ":1:" + hawa.getId() + ":1";
        preparer(capteurs).andExpect(jsonPath("$.membres[0].confirmation.code").value(code))
                .andExpect(jsonPath("$.membres[0].confirmation.texte").value("Abdel Mahamat perdra son vœu, son "
                        + "invitation à Hawa Ahmat et l'invitation reçue. Les étudiants concernés seront prévenus."));
        // Confirmation donnée sur un écran dépassé : elle ne vaut pas.
        reprendre(capteurs, null, List.of("PERTES:" + abdel.getId() + ":0::0"), abdel)
                .andExpect(status().isConflict());
        reprendre(capteurs, null, List.of(code), abdel).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select count(*) from liste_voeux", Long.class)).isZero();
        assertThat(jdbc.queryForList("select statut from invitation_binome", String.class)).containsExactly("ANNULEE");
        assertThat(evenements.stream(InvitationCaduque.class).map(c -> c.email() + " " + c.explication()))
                .containsExactlyInAnyOrder(
                        "hawa.ahmat@insta.example L'invitation de Abdel Mahamat n'est plus valable : Abdel Mahamat a "
                                + "déjà un projet cette année.",
                        "moussa.hassan@insta.example Votre invitation à Abdel Mahamat a été annulée : Abdel Mahamat a "
                                + "déjà un projet cette année.");
    }

    @Test
    void deuxEtudiantsReprisEnsembleNeSontPasPrevenusDeLeurPropreInvitation() throws Exception {
        appeler(abdel, json(post("/api/binome/invitation"), "{\"etudiantId\":" + fatime.getId() + "}"))
                .andExpect(status().isOk());
        reprendre(capteurs, null, List.of("PERTES:" + abdel.getId() + ":0:" + fatime.getId() + ":0",
                "PERTES:" + fatime.getId() + ":0::1"), abdel, fatime).andExpect(status().isOk());
        assertThat(evenements.stream(InvitationCaduque.class)).isEmpty();
    }

    @Test
    void lesEtudiantsQuiNePeuventPasReprendreSontRefusesAvecLaRaison() throws Exception {
        jdbc.update("update utilisateur set actif = false where id = ?", abdel.getId());
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("demandez à l'administrateur de le réactiver")));
        jdbc.update("update utilisateur set actif = true where id = ?", abdel.getId());

        jdbc.update("update profil_etudiant set filiere_id = ? where utilisateur_id = ?", ig.getId(), abdel.getId());
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat n'est plus inscrit en RT."));
        jdbc.update("update profil_etudiant set filiere_id = ? where utilisateur_id = ?", rt.getId(), abdel.getId());

        Projet autre = projet(active, "Autre", kaltouma, abdel);
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat a déjà un projet cette année."));
        reprendre(autre, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("seul un projet d'une année passée se reprend")));

        garder(GroupesEssai.binome(ref(active), ref(rt), ref(fatime), ref(hawa)));
        reprendre(capteurs, null, List.of(), fatime).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Un binôme est déjà formé cette année : Fatimé Ali et Hawa "
                        + "Ahmat."));
        reprendre(capteurs, null, List.of(), hawa).andExpect(status().isBadRequest());
        appeler(brahim, json(post(REPRISES + "/" + capteurs.getId()), "{\"etudiants\":[],\"confirmations\":[]}"))
                .andExpect(status().isBadRequest());
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre[0].refus").value(
                "Un binôme est déjà formé cette année : Fatimé Ali et Hawa Ahmat."));
    }

    // ---------- L'encadrant ----------

    @Test
    void unEncadrantPartiEstRemplaceEtLAuteurDOrigineResteVisible() throws Exception {
        reprendre(capteurs, kaltouma, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("garde son encadrant, Idriss Saleh")));
        Utilisateur nour = externe("Hissein", "Nour", "Banque du Ouaddaï");
        Utilisateur zara = externe("Adoum", "Zara", "Assurances du Batha");
        jdbc.update("update utilisateur set actif = false where id = ?", idriss.getId());
        jdbc.update("update sujet set entreprise = 'Banque du Ouaddaï' where id = ?", capteurs.getSujet().getId());

        preparer(capteurs).andExpect(jsonPath("$.encadrantParti").value(true))
                .andExpect(jsonPath("$.encadrants[*].nom", hasItem("Nour Hissein")))
                .andExpect(jsonPath("$.encadrants[*].nom", not(hasItem("Zara Adoum"))))
                .andExpect(jsonPath("$.encadrants[*].nom", not(hasItem("Idriss Saleh"))));
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("choisissez un remplaçant")));
        reprendre(capteurs, zara, List.of(), abdel).andExpect(status().isConflict());
        reprendre(capteurs, kaltouma, List.of(), abdel).andExpect(status().isOk())
                .andExpect(jsonPath("$.repris[0].encadrant").value("Kaltouma Djibrine"))
                .andExpect(jsonPath("$.repris[0].auteurOrigine").value("Idriss Saleh"));
        assertThat(em.find(Projet.class, capteurs.getId()).getEncadrant().getId()).isEqualTo(idriss.getId());
        assertThat(nour.isActif()).isTrue();

        Long copie = projetDe(abdel, active).getSujet().getId();
        appeler(kaltouma, get("/api/sujets/" + copie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.auteur.prenom").value("Kaltouma"))
                .andExpect(jsonPath("$.reprise.annee").value("2081-2082"))
                .andExpect(jsonPath("$.reprise.auteurOrigine").value("Idriss Saleh"));
        assertThat(journal().getFirst()).endsWith("Nouvel encadrant : Kaltouma Djibrine.");
    }

    // ---------- La copie du sujet et le groupe repris ----------

    @Test
    void laCopieDuSujetNeSeModifiePasEtNeCompteNiDansLOffreNiDansLExport() throws Exception {
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());
        Long copie = projetDe(abdel, active).getSujet().getId();
        String contenu = "{\"titre\":\"Autre\",\"description\":\"d\",\"objectifs\":\"o\",\"domaine\":\"Réseaux\","
                + "\"nbEtudiants\":1,\"filiereIds\":[" + rt.getId() + "],\"technologies\":[]}";
        appeler(idriss, json(put("/api/sujets/" + copie), contenu)).andExpect(status().isConflict());
        appeler(idriss, delete("/api/sujets/" + copie)).andExpect(status().isConflict());
        appeler(idriss, post("/api/sujets/" + copie + "/soumission")).andExpect(status().isConflict());

        appeler(idriss, get("/api/sujets/mes-sujets"))
                .andExpect(jsonPath("$[?(@.id == " + copie + ")].reprisDe").value("2081-2082"))
                .andExpect(jsonPath("$[?(@.id == " + copie + ")].statut").value("AFFECTE"));
        appeler(brahim, get("/api/sujets/catalogue")).andExpect(jsonPath("$.sujets", empty()));
        appeler(abdel, get("/api/sujets/" + copie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.modifiable").value(false));
        appeler(hawa, get("/api/sujets/" + copie)).andExpect(status().isNotFound());

        // L'export Excel et l'import, qui repère les doublons, ne la voient pas non plus.
        assertThat(sujets.deFilieres(active.getId(), List.of(rt.getId()))).isEmpty();
        assertThat(sujets.titresDe(active.getId(), idriss.getId())).isEmpty();
        appeler(brahim, get("/api/statistiques"))
                .andExpect(jsonPath("$.filieres[0].sujets.valides").value(0))
                .andExpect(jsonPath("$.filieres[0].sujets.pourvus").value(0))
                .andExpect(jsonPath("$.filieres[0].domaines", empty()))
                .andExpect(jsonPath("$.filieres[0].affectation.affectes").value(1))
                .andExpect(jsonPath("$.filieres[0].charges[0].projets").value(1));
    }

    @Test
    void leGroupeReprisNeFaitNiVoeuxNiBinome() throws Exception {
        Long stock = valide("Stock", kaltouma);
        voeux(stock);
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());

        appeler(abdel, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("vous n'avez pas de vœux à classer")));
        appeler(abdel, get("/api/voeux")).andExpect(jsonPath("$.reprisDe").value("2081-2082"))
                .andExpect(jsonPath("$.sujetAffecte.titre").value("Capteurs"));
        appeler(abdel, get("/api/binome")).andExpect(jsonPath("$.reprisDe").value("2081-2082"));
        appeler(abdel, get("/api/binome/camarades")).andExpect(jsonPath("$", empty()));
        appeler(abdel, json(post("/api/binome/invitation"), "{\"etudiantId\":" + hawa.getId() + "}"))
                .andExpect(status().isConflict());
        appeler(hawa, get("/api/binome/camarades")).andExpect(jsonPath("$[*].prenom", not(hasItem("Abdel"))));
        appeler(hawa, json(post("/api/binome/invitation"), "{\"etudiantId\":" + abdel.getId() + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat a déjà un projet cette année."));

        // Une invitation arrivée malgré tout (deux demandes simultanées) ne s'accepte pas.
        Invitation recue = new Invitation(garder(new Groupe(ref(active), ref(rt), ref(hawa))), ref(abdel));
        garder(recue);
        appeler(abdel, post("/api/binome/invitations/" + recue.getId() + "/acceptation"))
                .andExpect(status().isConflict());
        Invitation envoyee = garder(new Invitation(projetDe(abdel, active).getGroupe(), ref(moussa)));
        appeler(moussa, post("/api/binome/invitations/" + envoyee.getId() + "/acceptation"))
                .andExpect(status().isConflict());
    }

    @Test
    void lAffectationIgnoreLeGroupeReprisEtCompteSaPlaceChezLEncadrant() throws Exception {
        Long stock = valide("Stock", idriss);
        Long paie = valide("Paie", kaltouma);
        voeux(stock);
        appeler(hawa, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "," + paie + "]}"))
                .andExpect(status().isOk());
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());
        jdbc.update("update calendrier_voeux set date_limite = ?", Fuseau.aujourdhui().minusDays(1));
        garder(new MoyenneEtudiant(hawa.getId(), active.getId(), new BigDecimal("12.00"), ref(brahim)));

        String affectation = "/api/affectations/" + rt.getId();
        for (int i = 0; i < 2; i++) { // lancer, puis relancer : la reprise reste
            appeler(brahim, post(affectation + "/lancement")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.lignes", hasSize(1)))
                    // Idriss n'a qu'une place, prise par le projet repris : le deuxième vœu est retenu.
                    .andExpect(jsonPath("$.lignes[0].sujet.titre").value("Paie"))
                    .andExpect(jsonPath("$.sansVoeux[*].etudiantId", hasSize(2)))
                    .andExpect(jsonPath("$.sansVoeux[*].etudiantId", not(hasItem(abdel.getId().intValue()))))
                    .andExpect(jsonPath("$.etudiantsRepris").value(1))
                    .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(2))
                    .andExpect(jsonPath("$.sujetsLibres[0].placesRestantes").value(0));
        }
        appeler(brahim, get("/api/affectations"))
                .andExpect(jsonPath("$.filieres[0].etudiantsNonAffectes").value(2));
        appeler(brahim, json(put(affectation + "/etudiants/" + abdel.getId()), "{\"sujetId\":" + stock
                + ",\"forcer\":true}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("reprend un projet d'une année passée")));
        appeler(brahim, post(affectation + "/publication")).andExpect(status().isOk());
        assertThat(projetDe(abdel, active).getSujet().getTitre()).isEqualTo("Capteurs");
        assertThat(projetDe(hawa, active).getSujet().getTitre()).isEqualTo("Paie");

        // Fatimé, sans vœux, peut encore reprendre après la publication ; pas Hawa, déjà affectée.
        idrissSansLimite();
        reprendre(capteurs, null, List.of(), fatime).andExpect(status().isOk());
    }

    @Test
    void unGroupeDejaDansLeResultatDeLAffectationNEstPasRepris() throws Exception {
        Long stock = valide("Stock", kaltouma);
        voeux(stock);
        appeler(abdel, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isOk());
        jdbc.update("update calendrier_voeux set date_limite = ?", Fuseau.aujourdhui().minusDays(1));
        garder(new MoyenneEtudiant(abdel.getId(), active.getId(), new BigDecimal("12.00"), ref(brahim)));
        appeler(brahim, post("/api/affectations/" + rt.getId() + "/lancement")).andExpect(status().isOk());
        reprendre(capteurs, null, List.of("PERTES:" + abdel.getId() + ":1::0"), abdel)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("résultat de l'affectation de RT")));
    }

    // ---------- Jalons et planning ----------

    @Test
    void lesJalonsPassesAvantLaRepriseNeSontPasDesRetards() throws Exception {
        LocalDate hier = Fuseau.aujourdhui().minusDays(1);
        Jalon passe = garder(new Jalon(ref(rt), ref(active), "Cahier des charges", hier, ref(brahim)));
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());

        appeler(brahim, get("/api/avancement")).andExpect(jsonPath("$.filieres[0].projets[0].retards").value(0))
                .andExpect(jsonPath("$.filieres[0].jalons[0].enRetard").value(0));
        appeler(idriss, get("/api/tableau-de-bord/encadrant"))
                .andExpect(jsonPath("$.projets[0].retards", empty()));
        appeler(abdel, get("/api/tableau-de-bord/etudiant")).andExpect(jsonPath("$.retards", empty()));
        appeler(abdel, get("/api/jalons/mes-jalons"))
                .andExpect(jsonPath("$.filieres[0].projets[0].reprisLe").value(Fuseau.aujourdhui().toString()));

        Livrable tardif = garder(new Livrable(projetDe(abdel, active), em.getReference(Jalon.class, passe.getId()),
                1, "rapport.pdf", Format.PDF, 10, "cle-essai", ref(abdel)));
        assertThat(tardif.isEnRetard()).isFalse();

        // Repris depuis dix jours, le jalon d'hier est bien en retard.
        jdbc.update("update projet set repris_le = dateadd('DAY', -10, repris_le) where repris_le is not null");
        jdbc.update("delete from livrable");
        appeler(brahim, get("/api/avancement")).andExpect(jsonPath("$.filieres[0].projets[0].retards").value(1));
        appeler(abdel, get("/api/tableau-de-bord/etudiant")).andExpect(jsonPath("$.retards", hasSize(1)));
        appeler(idriss, get("/api/tableau-de-bord/encadrant"))
                .andExpect(jsonPath("$.projets[0].retards", contains("Cahier des charges")));
    }

    @Test
    void leDialogueAnnonceLEffetSurLePlanning() throws Exception {
        preparer(capteurs).andExpect(jsonPath("$.planning", nullValue()));
        Projet autre = projet(active, "Autre", kaltouma, hawa);
        PlanningsEssai.uneSoutenance(em, ref(rt), ref(active), em.find(Projet.class, autre.getId()), ref(admin), false);
        preparer(capteurs).andExpect(jsonPath("$.planning", containsString("avant d'être généré à nouveau")));

        jdbc.update("update planning set publie_le = current_timestamp, publie_par_id = ?", admin.getId());
        preparer(capteurs).andExpect(jsonPath("$.planning", startsWith("Les soutenances de RT ont commencé")));
        jdbc.update("update creneau set jour = ?", Fuseau.aujourdhui().plusDays(3));
        preparer(capteurs).andExpect(jsonPath("$.planning", containsString("retirer la publication")));

        // Au brouillon, la reprise bloque la publication jusqu'à une nouvelle génération.
        jdbc.update("update planning set publie_le = null, publie_par_id = null");
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());
        Long planning = jdbc.queryForObject("select id from planning", Long.class);
        appeler(brahim, get("/api/plannings/" + planning + "/publication"))
                .andExpect(jsonPath("$.blocages[*].projet", hasItem("Capteurs")));
    }

    // ---------- Annuler ----------

    @Test
    void uneRepriseSAnnuleTantQuePersonneNAEncoreTravaille() throws Exception {
        Map<String, List<Map<String, Object>>> avant = contenuDe(ancienne);
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());
        Projet repris = projetDe(abdel, active);
        appeler(brahim, delete(REPRISES + "/" + capteurs.getId())).andExpect(status().isNotFound());
        appeler(brahim, delete(REPRISES + "/" + repris.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.aReprendre", hasSize(1))).andExpect(jsonPath("$.repris", empty()));
        assertThat(contenuDe(ancienne)).isEqualTo(avant);
        assertThat(jdbc.queryForObject("select count(*) from sujet where annee_id = ?", Long.class, active.getId()))
                .isZero();
        assertThat(jdbc.queryForObject("select count(*) from groupe where annee_id = ?", Long.class, active.getId()))
                .isZero();
        assertThat(journal()).containsExactly("PROJET_REPRIS | RT | Abdel Mahamat | « Capteurs », projet de 2081-2082.",
                "REPRISE_ANNULEE | RT | Abdel Mahamat | « Capteurs », projet de 2081-2082.");
        assertThat(evenements.stream(AvisReprise.class).filter(AvisReprise::annulee)).hasSize(2);
        reprendre(capteurs, null, List.of(), abdel, fatime).andExpect(status().isOk());
    }

    @Test
    void uneRepriseNeSAnnulePlusApresUnLivrableUneReunionOuUnPlanning() throws Exception {
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isOk());
        Projet repris = projetDe(abdel, active);
        String adresse = REPRISES + "/" + repris.getId();

        Jalon jalon = garder(new Jalon(ref(rt), ref(active), "Rapport", Fuseau.aujourdhui().plusDays(9), ref(brahim)));
        garder(new Livrable(repris, jalon, 1, "rapport.pdf", Format.PDF, 10, "cle-essai", ref(abdel)));
        appeler(brahim, delete(adresse)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Un livrable est déjà déposé")));
        jdbc.update("delete from livrable");

        appeler(idriss, json(post("/api/reunions/projets/" + repris.getId()), "{\"date\":\"" + Fuseau.aujourdhui()
                + "\",\"resume\":\"Point d'étape\",\"taches\":[]}")).andExpect(status().is2xxSuccessful());
        appeler(brahim, delete(adresse)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Une réunion est déjà consignée")));
        jdbc.update("delete from reunion");

        PlanningsEssai.uneSoutenance(em, ref(rt), ref(active), em.find(Projet.class, repris.getId()), ref(admin),
                false);
        appeler(brahim, delete(adresse)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Le projet figure déjà dans le planning")));
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.repris[0].nonAnnulable",
                startsWith("Le projet figure déjà dans le planning")));
    }

    // ---------- Droits ----------

    @Test
    void seulsLeResponsableDeLaFiliereEtLAdministrateurReprennent() throws Exception {
        for (Utilisateur u : List.of(abdel, idriss)) {
            appeler(u, get(REPRISES)).andExpect(status().isForbidden());
            appeler(u, post(REPRISES + "/" + capteurs.getId())).andExpect(status().isForbidden());
        }
        Utilisateur autre = compte("Youssouf", "Amina", Role.RESPONSABLE);
        jdbc.update("update filiere set responsable_id = ? where id = ?", autre.getId(), ig.getId());
        appeler(autre, get(REPRISES)).andExpect(jsonPath("$.aReprendre", empty()));
        appeler(autre, get(REPRISES + "/" + capteurs.getId())).andExpect(status().isNotFound());
        appeler(autre, json(post(REPRISES + "/" + capteurs.getId()), "{\"etudiants\":[" + abdel.getId()
                + "],\"confirmations\":[]}")).andExpect(status().isNotFound());
        appeler(admin, get(REPRISES)).andExpect(jsonPath("$.aReprendre", hasSize(1)));
        AnneesArchivees.rendreActive(em, jdbc, active, false);
        appeler(admin, get(REPRISES)).andExpect(status().isConflict());
    }

    // ---------- Aides ----------

    /** Tout ce que l'année contient dans les tables touchées par une reprise, ligne par ligne. */
    private Map<String, List<Map<String, Object>>> contenuDe(AnneeUniversitaire a) {
        em.flush();
        String groupes = "(select id from groupe where annee_id = " + a.getId() + ")";
        String sujets = "(select id from sujet where annee_id = " + a.getId() + ")";
        String projets = "(select id from projet where groupe_id in " + groupes + ")";
        return Stream.of("annee_universitaire where id = " + a.getId(), "groupe where annee_id = " + a.getId(),
                "membre_groupe where groupe_id in " + groupes, "sujet where annee_id = " + a.getId(),
                "sujet_filiere where sujet_id in " + sujets, "sujet_technologie where sujet_id in " + sujets,
                "projet where groupe_id in " + groupes, "soutenance where projet_id in " + projets,
                "planning where annee_id = " + a.getId())
                .collect(Collectors.toMap(t -> t, t -> jdbc.queryForList("select * from " + t)));
    }

    private List<String> journal() {
        em.flush();
        return jdbc.query("select * from journal_action order by id", (r, i) -> String.join(" | ",
                r.getString("action"), r.getString("filieres"), r.getString("objet"), r.getString("detail")));
    }

    private ResultActions preparer(Projet p) throws Exception {
        return appeler(brahim, get(REPRISES + "/" + p.getId())).andExpect(status().isOk());
    }

    private ResultActions reprendre(Projet p, Utilisateur encadrant, List<String> confirmations,
            Utilisateur... etudiants) throws Exception {
        return appeler(brahim, json(post(REPRISES + "/" + p.getId()), "{\"etudiants\":"
                + Arrays.stream(etudiants).map(Utilisateur::getId).toList() + ",\"encadrantId\":"
                + (encadrant == null ? null : encadrant.getId()) + ",\"confirmations\":"
                + confirmations.stream().map(c -> "\"" + c + "\"").toList() + "}"));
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
        return requete.contentType(MediaType.APPLICATION_JSON).content(corps);
    }

    private Projet projetDe(Utilisateur etudiant, AnneeUniversitaire annee) {
        em.flush();
        em.clear();
        return em.createQuery("select p from Projet p join p.groupe.membres m where m.etudiant.id = :e"
                + " and p.groupe.annee.id = :a", Projet.class).setParameter("e", etudiant.getId())
                .setParameter("a", annee.getId()).getSingleResult();
    }

    private Projet projet(AnneeUniversitaire annee, String titre, Utilisateur encadrant, Utilisateur... etudiants) {
        Sujet s = new Sujet(ref(encadrant), ref(annee), new Sujet.Contenu(titre, "Une description", "Des objectifs",
                null, "Réseaux", etudiants.length, List.of(ref(rt)), List.of("Linux")));
        s.soumettre();
        s.valider(ref(brahim));
        Groupe g = Groupe.repris(ref(annee), ref(rt), Arrays.stream(etudiants).map(this::ref).toList());
        return garder(new Projet(garder(g), garder(s)));
    }

    private Long valide(String titre, Utilisateur auteur) {
        Sujet s = new Sujet(ref(auteur), ref(active), new Sujet.Contenu(titre, "Une description", "Des objectifs",
                null, "Réseaux", 1, List.of(ref(rt)), List.of()));
        s.soumettre();
        s.valider(ref(brahim));
        return garder(s).getId();
    }

    private void voeux(Long sujet) {
        assertThat(sujet).isNotNull();
        garder(new CalendrierVoeux(ref(rt), ref(active), Fuseau.aujourdhui().plusDays(5), ref(brahim)));
    }

    private Long soutenance(boolean publiee) {
        PlanningsEssai.uneSoutenance(em, ref(rt), ref(ancienne), em.find(Projet.class, capteurs.getId()), ref(admin),
                publiee);
        return jdbc.queryForObject("select id from soutenance where projet_id = ?", Long.class, capteurs.getId());
    }

    /** Une seule note, celle de l'encadrant, sur un critère. */
    private void noter(Long soutenance) {
        jdbc.update("insert into grille_evaluation (filiere_id, annee_id, auteur_id) values (?, ?, ?)", rt.getId(),
                ancienne.getId(), brahim.getId());
        jdbc.update("insert into critere (grille_id, libelle, libelle_normalise, ponderation, ordre)"
                + " values ((select max(id) from grille_evaluation), 'Oral', 'oral', 100, 1)");
        jdbc.update("insert into note (membre_jury_id, critere_id, valeur, date_modification) values"
                + " ((select min(id) from membre_jury where soutenance_id = ?), (select max(id) from critere), 12,"
                + " current_timestamp)", soutenance);
    }

    private void idrissSansLimite() {
        jdbc.update("update profil_enseignant set capacite_encadrement = 9 where utilisateur_id = ?", idriss.getId());
    }

    private AnneeUniversitaire annee(String libelle, int debutDansJours) {
        LocalDate debut = Fuseau.aujourdhui().plusDays(debutDansJours);
        return garder(new AnneeUniversitaire(libelle, debut, debut.plusDays(300)));
    }

    private Utilisateur enseignant(String nom, String prenom, int capacite) {
        Utilisateur u = compte(nom, prenom, Role.ENSEIGNANT);
        garder(new ProfilEnseignant(u, "Maître-assistant", gi, capacite));
        return u;
    }

    private Utilisateur externe(String nom, String prenom, String entreprise) {
        Utilisateur u = compte(nom, prenom, Role.ENCADRANT_EXTERNE);
        garder(new ProfilExterne(u, entreprise, null));
        return u;
    }

    private Utilisateur etudiant(String nom, String prenom) {
        Utilisateur u = compte(nom, prenom, Role.ETUDIANT);
        garder(new ProfilEtudiant(u, "RT-" + prenom, rt));
        return u;
    }

    private Utilisateur compte(String nom, String prenom, Role role) {
        return garder(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private Utilisateur ref(Utilisateur u) {
        return em.find(Utilisateur.class, u.getId());
    }

    private Filiere ref(Filiere f) {
        return em.find(Filiere.class, f.getId());
    }

    private AnneeUniversitaire ref(AnneeUniversitaire a) {
        return em.find(AnneeUniversitaire.class, a.getId());
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        em.flush();
        return entite;
    }
}
