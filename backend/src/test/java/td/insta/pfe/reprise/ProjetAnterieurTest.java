package td.insta.pfe.reprise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.reprise.EvenementsReprise.AvisReprise;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** US-80 : un projet commencé avant la plateforme, décrit dans un petit formulaire, continue cette année. */
class ProjetAnterieurTest extends EssaiReprise {

    @Test
    void leFormulaireProposeLesEtudiantsSansProjetEtLesEncadrants() throws Exception {
        Utilisateur nour = externe("Hissein", "Nour", "Banque du Ouaddaï");
        assertThat(nour.isActif()).isTrue();
        appeler(brahim, get(adresse())).andExpect(status().isOk())
                .andExpect(jsonPath("$.filiere").value("RT")).andExpect(jsonPath("$.anneeActive").value("2082-2083"))
                // Abdel et Fatimé ont un projet dans la plateforme : il se reprend, il ne se ressaisit pas.
                .andExpect(jsonPath("$.etudiants[*].nom", contains("Hawa Ahmat", "Moussa Hassan")))
                .andExpect(jsonPath("$.encadrants[*].nom", hasItem("Kaltouma Djibrine")))
                .andExpect(jsonPath("$.encadrants[*].entreprise", hasItem("Banque du Ouaddaï")))
                .andExpect(jsonPath("$.planning", nullValue()));
        garder(GroupesEssai.binome(ref(active), ref(rt), ref(hawa), ref(moussa)));
        appeler(brahim, get(adresse())).andExpect(jsonPath("$.etudiants", empty()));
        appeler(brahim, get(REPRISES)).andExpect(jsonPath("$.filieres[*].code", contains("RT")));
    }

    @Test
    void leProjetContinueCommeUnProjetReprisPuisSAnnule() throws Exception {
        ajouter("2079-2080", kaltouma, List.of(), hawa, moussa).andExpect(status().isOk())
                .andExpect(jsonPath("$.repris[0].titre").value("Annuaire"))
                .andExpect(jsonPath("$.repris[0].anterieur").value(true))
                .andExpect(jsonPath("$.repris[0].anneeOrigine").value("2079-2080"))
                .andExpect(jsonPath("$.repris[0].etudiants", contains("Hawa Ahmat", "Moussa Hassan")))
                .andExpect(jsonPath("$.repris[0].auteurOrigine", nullValue()));
        Projet p = projetDe(hawa, active);
        assertThat(p.getOrigine()).isNull();
        assertThat(p.estRepris()).isTrue();
        assertThat(p.getSujet().getNbEtudiants()).isEqualTo(2);
        assertThat(p.getSujet().getEntreprise()).isNull();
        assertThat(journal()).containsExactly("PROJET_ANTERIEUR_AJOUTE | RT | Hawa Ahmat et Moussa Hassan | "
                + "« Annuaire », commencé en 2079-2080. Encadrant : Kaltouma Djibrine.");
        assertThat(evenements.stream(AvisReprise.class).map(AvisReprise::email)).containsExactlyInAnyOrder(
                hawa.getEmail(), moussa.getEmail(), kaltouma.getEmail());

        // Il suit les mêmes règles que les autres projets repris : ni vœux, ni binôme, ni offre de sujets.
        appeler(hawa, get("/api/voeux")).andExpect(jsonPath("$.reprisDe").value("2079-2080"));
        appeler(hawa, get("/api/sujets/" + p.getSujet().getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.reprise.annee").value("2079-2080"));
        appeler(brahim, get("/api/sujets/catalogue")).andExpect(jsonPath("$.sujets", empty()));
        ajouter("2079-2080", kaltouma, List.of(), hawa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Hawa Ahmat a déjà un projet cette année."));

        appeler(brahim, delete(REPRISES + "/" + p.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.repris", empty()));
        assertThat(evenements.stream(AvisReprise.class).filter(AvisReprise::annulee)).hasSize(3)
                .allMatch(AvisReprise::anterieur);
        assertThat(journal()).hasSize(2);
    }

    @Test
    void unEncadrantExterneApporteSonEntreprise() throws Exception {
        Utilisateur nour = externe("Hissein", "Nour", "Banque du Ouaddaï");
        ajouter("2079-2080", nour, List.of(), hawa).andExpect(status().isOk());
        assertThat(projetDe(hawa, active).getSujet().getEntreprise()).isEqualTo("Banque du Ouaddaï");
        assertThat(projetDe(hawa, active).getSujet().getNbEtudiants()).isEqualTo(1);
    }

    @Test
    void lesPertesEtLeDepassementSeConfirment() throws Exception {
        projet(active, "Paie", kaltouma, abdel);
        Long stock = valide("Stock", idriss);
        voeux(stock);
        appeler(hawa, json(put("/api/voeux"), "{\"version\":null,\"sujets\":[" + stock + "]}"))
                .andExpect(status().isOk());
        String pertes = "PERTES:" + hawa.getId() + ":1::0";
        jdbc.update("update profil_enseignant set capacite_encadrement = 0 where utilisateur_id = ?", kaltouma.getId());
        String capacite = "CAPACITE:" + kaltouma.getId() + ":0";
        appeler(brahim, get(adresse())).andExpect(jsonPath("$.etudiants[0].confirmation.code").value(pertes));
        ajouter("2079-2080", kaltouma, List.of(pertes), hawa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("À confirmer avant de reprendre ce projet")));
        ajouter("2079-2080", kaltouma, List.of(pertes, capacite), hawa).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from liste_voeux", Long.class)).isZero();
    }

    @Test
    void lesDemandesQuiNeConviennentPasSontRefusees() throws Exception {
        ajouter("2082-2083", kaltouma, List.of(), hawa).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le projet doit avoir commencé avant 2082-2083."));
        ajouter("2079-2081", kaltouma, List.of(), hawa).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", startsWith("L'année doit s'écrire")));
        ajouter("2079", kaltouma, List.of(), hawa).andExpect(status().isBadRequest());
        ajouter("2079-2080", moussa, List.of(), hawa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cette personne ne peut pas encadrer ce projet."));
        ajouter("2079-2080", kaltouma, List.of(), abdel).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Abdel Mahamat a déjà un projet dans la plateforme, de "
                        + "2081-2082."));
        ajouter("2079-2080", kaltouma, List.of(), brahim).andExpect(status().isNotFound());
        jdbc.update("update utilisateur set actif = false where id = ?", hawa.getId());
        ajouter("2079-2080", kaltouma, List.of(), hawa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("est désactivé")));
        garder(GroupesEssai.binome(ref(active), ref(rt), ref(moussa), ref(fatime)));
        ajouter("2079-2080", kaltouma, List.of(), moussa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", startsWith("Un binôme est déjà formé")));
        assertThat(journal()).isEmpty();
    }

    @Test
    void seulsLeResponsableDeLaFiliereEtLAdministrateurAjoutent() throws Exception {
        for (Utilisateur u : List.of(abdel, idriss)) {
            appeler(u, get(adresse())).andExpect(status().isForbidden());
            appeler(u, post(adresse())).andExpect(status().isForbidden());
        }
        Utilisateur autre = compte("Youssouf", "Amina", Role.RESPONSABLE);
        jdbc.update("update filiere set responsable_id = ? where id = ?", autre.getId(), ig.getId());
        appeler(autre, get(adresse())).andExpect(status().isNotFound());
        ajouterPar(autre, "2079-2080", kaltouma, List.of(), hawa).andExpect(status().isNotFound());
        ajouterPar(admin, "2079-2080", kaltouma, List.of(), hawa).andExpect(status().isOk());
    }

    private String adresse() {
        return REPRISES + "/anterieurs/" + rt.getId();
    }

    private ResultActions ajouter(String annee, Utilisateur encadrant, List<String> confirmations,
            Utilisateur... etudiants) throws Exception {
        return ajouterPar(brahim, annee, encadrant, confirmations, etudiants);
    }

    private ResultActions ajouterPar(Utilisateur auteur, String annee, Utilisateur encadrant,
            List<String> confirmations, Utilisateur... etudiants) throws Exception {
        return appeler(auteur, json(post(adresse()), "{\"etudiants\":"
                + Arrays.stream(etudiants).map(Utilisateur::getId).toList()
                + ",\"titre\":\" Annuaire \",\"domaine\":\"Web\",\"description\":\"Un annuaire.\",\"encadrantId\":"
                + encadrant.getId() + ",\"annee\":\"" + annee + "\",\"confirmations\":"
                + confirmations.stream().map(c -> "\"" + c + "\"").toList() + "}"));
    }
}
