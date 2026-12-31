package td.insta.pfe.reprise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.reprise.EvenementsReprise.AvisReinscription;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-80 : Abdel et Fatimé ont soutenu l'an dernier. Ils sortent de toutes les listes de l'année, sauf si le
 * responsable les réinscrit ; Hawa et Moussa n'ont jamais eu de projet et ne sont pas concernés.
 */
class AnciensEtudiantsTest extends EssaiReprise {

    private static final String SOUTENU = "Vous avez déjà soutenu votre projet, en 2081-2082.";

    private static final String RENONCER = ",\"renoncerReprise\":true";

    /** Hawa seule obtient un sujet au lancement. */
    private static final int AFFECTES = 1;

    @BeforeEach
    void soutenir() {
        publierLesResultats(capteurs, ancienne);
        AnneesArchivees.archiver(em, jdbc, ancienne, admin);
    }

    // ---------- Hors des listes ----------

    @Test
    void quiASoutenuSortDesListesDuResponsable() throws Exception {
        inscrits(2);
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre", empty()))
                .andExpect(jsonPath("$.dejaSoutenus[*].nom", contains("Abdel Mahamat", "Fatimé Ali")))
                .andExpect(jsonPath("$.dejaSoutenus[0].annee").value("2081-2082"))
                .andExpect(jsonPath("$.dejaSoutenus[0].titre").value("Capteurs"))
                .andExpect(jsonPath("$.dejaSoutenus[0].dansLesListes").value(false))
                .andExpect(jsonPath("$.dejaSoutenus[0].note").doesNotExist());
        appeler(admin, get("/api/tableau-de-bord/administrateur"))
                .andExpect(jsonPath("$.departements[0].filieres[?(@.code == 'RT')].etudiants").value(4))
                .andExpect(jsonPath("$.departements[0].filieres[?(@.code == 'RT')].dejaSoutenu").value(2));
    }

    @Test
    void sesMoyennesEtUneAttributionSontRefusees() throws Exception {
        String moyennes = "/api/moyennes/" + rt.getId();
        appeler(brahim, json(put(moyennes + "/" + abdel.getId()), "{\"moyenne\":12}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Abdel Mahamat a déjà soutenu, en 2081-2082")));
        importer("matricule;moyenne\nRT-Abdel;12\nRT-Hawa;13\nRT-Inconnu;14\n")
                .andExpect(jsonPath("$.erreurs", hasSize(2)))
                .andExpect(jsonPath("$.erreurs[0].messages[0]", startsWith("Abdel Mahamat a déjà soutenu")))
                .andExpect(jsonPath("$.erreurs[1].messages[0]", startsWith("Aucun étudiant de RT")));

        lancerLAffectation();
        appeler(brahim, json(put("/api/affectations/" + rt.getId() + "/etudiants/" + abdel.getId()),
                "{\"sujetId\":" + valide("Paie", kaltouma) + ",\"forcer\":true}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("réinscrivez d'abord cet étudiant")));
        assertThat(groupesDe(abdel)).isZero();
    }

    /** Un vœu, une invitation ou une acceptation crée un groupe : aucun ne doit le réinscrire tout seul. */
    @Test
    void ilNePeutPasSeReinscrireLuiMeme() throws Exception {
        Long stock = valide("Stock", kaltouma);
        voeux(stock);
        appeler(abdel, get("/api/voeux")).andExpect(jsonPath("$.dejaSoutenu").value("2081-2082"));
        appeler(abdel, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", startsWith(SOUTENU)));
        appeler(abdel, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu").value("2081-2082"));
        appeler(abdel, get("/api/binome/camarades")).andExpect(jsonPath("$", empty()));
        appeler(abdel, json(post("/api/binome/invitation"), "{\"etudiantId\":" + hawa.getId() + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", startsWith(SOUTENU)));
        appeler(hawa, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu", nullValue()));
        appeler(hawa, get("/api/binome/camarades")).andExpect(jsonPath("$[*].prenom", contains("Moussa")));
        appeler(hawa, json(post("/api/binome/invitation"), "{\"etudiantId\":" + abdel.getId() + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat a déjà soutenu son projet, en 2081-2082."));
        assertThat(groupesDe(abdel)).isZero();
    }

    @Test
    void sonTableauDeBordLeDitEtIlNeRecoitPasLesJalons() throws Exception {
        appeler(abdel, get("/api/tableau-de-bord/etudiant")).andExpect(status().isOk())
                .andExpect(jsonPath("$.dejaSoutenu").value("2081-2082"))
                .andExpect(jsonPath("$.etapes", nullValue())).andExpect(jsonPath("$.projet", nullValue()));
        appeler(abdel, get("/api/jalons/mes-jalons")).andExpect(jsonPath("$.filieres", empty()));
        appeler(brahim, json(put("/api/jalons/" + rt.getId()), "{\"jalons\":[{\"id\":null,\"nom\":\"Rapport\","
                + "\"dateLimite\":\"" + Fuseau.aujourdhui().plusDays(20) + "\"}]}")).andExpect(status().isOk());
        assertThat(evenements.stream(AvisJalons.class).map(AvisJalons::email))
                .containsExactlyInAnyOrder(hawa.getEmail(), moussa.getEmail());
    }

    @Test
    void laRegleVautParFiliereEtPourLesResultatsDUneAutreAnnee() throws Exception {
        // Diplômé de RT, Abdel s'inscrit en IG : il y est un étudiant comme un autre.
        jdbc.update("update profil_etudiant set filiere_id = ? where utilisateur_id = ?", ig.getId(), abdel.getId());
        jdbc.update("update filiere set responsable_id = ? where id = ?", brahim.getId(), ig.getId());
        appeler(abdel, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu", nullValue()));
        appeler(brahim, get("/api/moyennes/" + ig.getId()))
                .andExpect(jsonPath("$.etudiants[*].prenom", contains("Abdel")));

        // Des résultats publiés cette année ne retirent personne avant l'année suivante.
        Projet paie = projet(active, "Paie", kaltouma, hawa);
        jdbc.update("delete from validation_notes");
        em.flush();
        em.clear();
        publierLesResultats(paie, active);
        appeler(hawa, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu", nullValue()));
    }

    @Test
    void unProjetQuiAttendDEtreReprisNEstPasSansVoeux() throws Exception {
        jdbc.update("delete from validation_notes");
        lancerLAffectation();
        appeler(brahim, get("/api/affectations/" + rt.getId()))
                .andExpect(jsonPath("$.aReprendre[*].membres[0].nom", contains("Fatimé Ali", "Abdel Mahamat")))
                .andExpect(jsonPath("$.statistiques.etudiants").value(4))
                .andExpect(jsonPath("$.sansVoeux[*].membres[*].nom", not(hasItem("Abdel Mahamat"))));
        nonAffectes(3);
        // Il peut encore choisir un nouveau sujet : il figure toujours parmi les étudiants de l'année.
        appeler(abdel, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu", nullValue()));
        inscritsSansAffectation(4);
    }

    @Test
    void unNouveauSujetALaPlaceDeLaRepriseSeConfirme() throws Exception {
        jdbc.update("delete from validation_notes");
        lancerLAffectation();
        Long paie = valide("Paie", kaltouma);
        nouveauSujet(abdel, paie, "").andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Le projet de Abdel Mahamat, « Capteurs » (2081-2082), attend d'être repris : confirmez pour lui "
                        + "attribuer un nouveau sujet à la place."));
        nouveauSujet(abdel, paie, ",\"renoncerReprise\":false").andExpect(status().isConflict());
        // Confirmer la capacité ne vaut pas confirmation de la reprise ; rien n'a été créé.
        assertThat(jdbc.queryForObject("select count(*) from membre_groupe where etudiant_id = ? and annee_id = ?",
                Long.class, abdel.getId(), active.getId())).isZero();
        appeler(idriss, json(put("/api/affectations/" + rt.getId() + "/etudiants/" + abdel.getId()),
                "{\"sujetId\":" + paie + ",\"renoncerReprise\":true}")).andExpect(status().isForbidden());
    }

    @Test
    void avantLaPublicationIlPrendUnNouveauSujetEtNAttendPlusSonProjet() throws Exception {
        jdbc.update("delete from validation_notes");
        lancerLAffectation();
        enAttente("Fatimé Ali", "Abdel Mahamat");
        nouveauSujet(abdel, valide("Paie", kaltouma), RENONCER).andExpect(status().isOk())
                .andExpect(jsonPath("$.aReprendre[*].etudiantId", contains(fatime.getId().intValue())))
                .andExpect(jsonPath("$.aReprendre[0].titre").value("Capteurs"))
                .andExpect(jsonPath("$.aReprendre[0].annee").value("2081-2082"))
                .andExpect(jsonPath("$.sansVoeux[*].etudiantId", not(hasItem(abdel.getId().intValue()))))
                .andExpect(jsonPath("$.lignes", hasSize(2)))
                .andExpect(jsonPath("$.statistiques.etudiants").value(4))
                .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(AFFECTES + 1));
        nonAffectes(4 - AFFECTES - 1);
        // Son binôme d'alors peut encore reprendre le projet, sans lui.
        enAttente("Fatimé Ali");
        reprendre(capteurs, null, List.of(), abdel).andExpect(status().isConflict());

        nouveauSujet(fatime, valide("Annuaire", kaltouma), RENONCER).andExpect(status().isOk())
                .andExpect(jsonPath("$.aReprendre", empty()));
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre", empty()));
        appeler(brahim, post("/api/affectations/" + rt.getId() + "/publication")).andExpect(status().isOk());
        assertThat(projetDe(abdel, active).getSujet().getTitre()).isEqualTo("Paie");
        assertThat(projetDe(abdel, active).estRepris()).isFalse();
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre", empty()))
                .andExpect(jsonPath("$.repris", empty()));
    }

    @Test
    void apresLaPublicationSonProjetEstCreeAussitot() throws Exception {
        jdbc.update("delete from validation_notes");
        lancerLAffectation();
        appeler(brahim, post("/api/affectations/" + rt.getId() + "/publication")).andExpect(status().isOk());
        Long paie = valide("Paie", kaltouma);
        nouveauSujet(abdel, paie, "").andExpect(status().isConflict());
        nouveauSujet(abdel, paie, RENONCER).andExpect(status().isOk())
                .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(AFFECTES + 1));
        assertThat(projetDe(abdel, active).getSujet().getTitre()).isEqualTo("Paie");
        nonAffectes(4 - AFFECTES - 1);
        enAttente("Fatimé Ali");
    }

    @Test
    void reprisEntreLAffichageEtLeClicIlGardeSonProjet() throws Exception {
        jdbc.update("delete from validation_notes");
        lancerLAffectation();
        appeler(brahim, get("/api/affectations/" + rt.getId())).andExpect(jsonPath("$.aReprendre", hasSize(2)));
        idrissSansLimite();
        reprendre(capteurs, null, List.of("SANS_NOTE"), abdel).andExpect(status().isOk());
        nouveauSujet(abdel, valide("Paie", kaltouma), RENONCER).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Ce groupe reprend un projet d'une année passée")));
        assertThat(projetDe(abdel, active).getSujet().getTitre()).isEqualTo("Capteurs");
    }

    private ResultActions nouveauSujet(Utilisateur etudiant, Long sujet, String confirmation) throws Exception {
        return appeler(brahim, json(put("/api/affectations/" + rt.getId() + "/etudiants/" + etudiant.getId()),
                "{\"sujetId\":" + sujet + ",\"forcer\":true" + confirmation + "}"));
    }

    /** Ceux que la page « Projets repris » propose encore pour « Capteurs ». */
    private void enAttente(String... noms) throws Exception {
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.aReprendre", hasSize(1)))
                .andExpect(jsonPath("$.aReprendre[0].refus", nullValue()))
                .andExpect(jsonPath("$.aReprendre[0].etudiants", containsInAnyOrder(noms)));
    }

    private void nonAffectes(int n) throws Exception {
        appeler(brahim, get("/api/affectations")).andExpect(jsonPath("$.filieres[0].etudiantsNonAffectes").value(n));
    }

    // ---------- Réinscrire cette année ----------

    @Test
    void unEtudiantReinscritRevientPartoutEtPrendUnNouveauSujet() throws Exception {
        reinscrire(abdel).andExpect(status().isOk())
                .andExpect(jsonPath("$.dejaSoutenus[0].dansLesListes").value(true))
                .andExpect(jsonPath("$.dejaSoutenus[0].nonAnnulable", nullValue()))
                .andExpect(jsonPath("$.dejaSoutenus[1].dansLesListes").value(false));
        reinscrire(abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat est déjà dans les listes de cette année."));
        reinscrire(hawa).andExpect(status().isConflict());
        inscrits(3);
        assertThat(evenements.stream(AvisReinscription.class).map(AvisReinscription::email))
                .containsExactly(abdel.getEmail());
        assertThat(jdbc.queryForObject("select count(*) from notification where lien = '/voeux'", Long.class)).isOne();
        assertThat(journal()).containsExactly("ETUDIANT_REINSCRIT | RT | Abdel Mahamat | null");

        // Il rejoint Hawa : son groupe seul disparaît, mais il reste dans les listes grâce au binôme.
        appeler(hawa, get("/api/binome/camarades")).andExpect(jsonPath("$[*].prenom", hasItem("Abdel")));
        appeler(hawa, json(post("/api/binome/invitation"), "{\"etudiantId\":" + abdel.getId() + "}"))
                .andExpect(status().isOk());
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.dejaSoutenus[0].nonAnnulable",
                startsWith("Une invitation attend une réponse")));
        Long recue = jdbc.queryForObject("select id from invitation_binome", Long.class);
        appeler(abdel, post("/api/binome/invitations/" + recue + "/acceptation")).andExpect(status().isOk());
        appeler(abdel, get("/api/binome")).andExpect(jsonPath("$.complet").value(true))
                .andExpect(jsonPath("$.dejaSoutenu", nullValue()));
        inscrits(3);
        annuler(abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Un binôme est déjà formé")));
    }

    @Test
    void sansVoeuxIlRecoitUnSujetDuResponsable() throws Exception {
        reinscrire(abdel).andExpect(status().isOk());
        lancerLAffectation();
        String affectation = "/api/affectations/" + rt.getId();
        appeler(brahim, get(affectation)).andExpect(jsonPath("$.sansVoeux[*].etudiantId",
                hasItem(abdel.getId().intValue())));
        appeler(brahim, json(put(affectation + "/etudiants/" + abdel.getId()),
                "{\"sujetId\":" + valide("Paie", kaltouma) + ",\"forcer\":true}")).andExpect(status().isOk());
        annuler(abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Son groupe figure dans le résultat")));
        appeler(brahim, post(affectation + "/publication")).andExpect(status().isOk());
        assertThat(projetDe(abdel, active).getSujet().getTitre()).isEqualTo("Paie");
        assertThat(projetDe(abdel, active).estRepris()).isFalse();
        annuler(abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Un sujet lui est déjà affecté")));
    }

    @Test
    void uneReinscriptionSAnnuleTantQueRienNEstFait() throws Exception {
        annuler(abdel).andExpect(status().isNotFound());
        reinscrire(abdel).andExpect(status().isOk());
        Long stock = valide("Stock", kaltouma);
        voeux(stock);
        appeler(abdel, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isOk());
        annuler(abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Des vœux sont déjà classés")));
        jdbc.update("delete from voeu");
        jdbc.update("delete from liste_voeux");
        annuler(abdel).andExpect(status().isOk())
                .andExpect(jsonPath("$.dejaSoutenus[0].dansLesListes").value(false));
        inscrits(2);
        assertThat(journal()).containsExactly("ETUDIANT_REINSCRIT | RT | Abdel Mahamat | null",
                "REINSCRIPTION_ANNULEE | RT | Abdel Mahamat | null");
        // Hawa a un groupe cette année sans avoir jamais soutenu : ce n'est pas une réinscription.
        appeler(hawa, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isOk());
        annuler(hawa).andExpect(status().isNotFound());
    }

    @Test
    void unAnPlusTardIlFautLeReinscrireDeNouveauSIlNAPasEuDeProjet() throws Exception {
        reinscrire(abdel).andExpect(status().isOk());
        reinscrire(fatime).andExpect(status().isOk());
        jdbc.update("delete from membre_groupe where etudiant_id = ? and annee_id = ?", fatime.getId(), active.getId());
        projet(active, "Nouveau", kaltouma, fatime);
        AnneeUniversitaire suivante = annee("2083-2084", -5);
        AnneesArchivees.rendreActive(em, jdbc, active, false);
        AnneesArchivees.rendreActive(em, jdbc, suivante, true);
        appeler(brahim, get(REPRISES))
                .andExpect(jsonPath("$.dejaSoutenus[*].nom", contains("Abdel Mahamat")))
                .andExpect(jsonPath("$.aReprendre[*].titre", contains("Nouveau")));
        appeler(abdel, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu").value("2081-2082"));
        appeler(fatime, get("/api/binome")).andExpect(jsonPath("$.dejaSoutenu", nullValue()));
    }

    @Test
    void unCompteDesactiveNeSeReinscritPas() throws Exception {
        jdbc.update("update utilisateur set actif = false where id = ?", abdel.getId());
        reinscrire(abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("est désactivé")));
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.dejaSoutenus[0].refus").value("Compte désactivé."));
    }

    @Test
    void seulsLeResponsableDeLaFiliereEtLAdministrateurReinscrivent() throws Exception {
        String adresse = REPRISES + "/reinscriptions/" + abdel.getId();
        for (Utilisateur u : List.of(abdel, idriss)) {
            appeler(u, post(adresse)).andExpect(status().isForbidden());
            appeler(u, delete(adresse)).andExpect(status().isForbidden());
        }
        Utilisateur autre = compte("Youssouf", "Amina", Role.RESPONSABLE);
        jdbc.update("update filiere set responsable_id = ? where id = ?", autre.getId(), ig.getId());
        appeler(autre, get(REPRISES)).andExpect(jsonPath("$.dejaSoutenus", empty()));
        appeler(autre, post(adresse)).andExpect(status().isNotFound());
        appeler(autre, delete(adresse)).andExpect(status().isNotFound());
        appeler(admin, post(adresse)).andExpect(status().isOk());
        appeler(admin, delete(adresse)).andExpect(status().isOk());
    }

    // ---------- Aides ----------

    private ResultActions reinscrire(Utilisateur u) throws Exception {
        return appeler(brahim, post(REPRISES + "/reinscriptions/" + u.getId()));
    }

    private ResultActions annuler(Utilisateur u) throws Exception {
        return appeler(brahim, delete(REPRISES + "/reinscriptions/" + u.getId()));
    }

    /** Le même nombre d'étudiants partout : moyennes et statistiques. */
    private void inscrits(int n) throws Exception {
        appeler(brahim, get("/api/moyennes/" + rt.getId())).andExpect(jsonPath("$.etudiants", hasSize(n)));
        inscritsSansAffectation(n);
    }

    private void inscritsSansAffectation(int n) throws Exception {
        appeler(brahim, get("/api/statistiques"))
                .andExpect(jsonPath("$.filieres[0].affectation.etudiants").value(n));
    }

    private Long groupesDe(Utilisateur u) {
        em.flush();
        return jdbc.queryForObject("select count(*) from membre_groupe where etudiant_id = ? and annee_id = ?",
                Long.class, u.getId(), active.getId());
    }

    private ResultActions importer(String csv) throws Exception {
        return appeler(brahim, multipart("/api/moyennes/" + rt.getId() + "/import?simulation=true")
                .file(new MockMultipartFile("fichier", "moyennes.csv", "text/csv",
                        csv.getBytes(StandardCharsets.UTF_8)))).andExpect(status().isOk());
    }

    /** Hawa a classé un sujet ; les vœux sont clos et l'affectation de RT est lancée. */
    private void lancerLAffectation() throws Exception {
        Long stock = valide("Stock", kaltouma);
        voeux(stock);
        appeler(hawa, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isOk());
        jdbc.update("update calendrier_voeux set date_limite = ?", Fuseau.aujourdhui().minusDays(1));
        appeler(brahim, json(put("/api/moyennes/" + rt.getId() + "/" + hawa.getId()), "{\"moyenne\":12}"))
                .andExpect(status().isOk());
        appeler(brahim, post("/api/affectations/" + rt.getId() + "/lancement")).andExpect(status().isOk());
    }
}
