package td.insta.pfe.compte;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.auth.JetonMotDePasseRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** Import CSV des étudiants (US-12). Données fictives uniquement. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ImportEtudiantsTest {

    private static final String ENTETE = "nom;prenom;email;matricule;filiere\n";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private ProfilEtudiantRepository profils;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private JetonMotDePasseRepository jetons;

    private Filiere gl;

    @BeforeEach
    void preparer() throws Exception {
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        filieres.save(new Filiere("RT", "Réseaux et télécoms", Niveau.LICENCE, gi, null));
        Filiere ancienne = filieres.save(new Filiere("SI", "Systèmes d'information", Niveau.LICENCE, gi, null));
        mockMvc.perform(patch("/api/admin/filieres/" + ancienne.getId() + "/activation").with(admin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"actif\":false}"))
                .andExpect(status().isOk());
        Utilisateur existant = utilisateurs.save(new Utilisateur("Moussa", "Ali", "ali.moussa@insta.td", "x",
                Role.ETUDIANT));
        profils.save(new ProfilEtudiant(existant, "GL-2025-001", gl));
    }

    @Test
    void importeSoixanteEtudiantsApresUnApercu() throws Exception {
        StringBuilder csv = new StringBuilder("﻿" + ENTETE);   // BOM ajouté par Excel
        for (int i = 1; i <= 60; i++) {
            csv.append("Nom%02d;\"Prénom, %d\";etudiant%02d@insta.td;GL-2026-%03d;%s\n"
                    .formatted(i, i, i, i, i % 2 == 0 ? "gl" : "RT"));
        }
        byte[] fichier = csv.toString().getBytes(StandardCharsets.UTF_8);
        long comptesAvant = utilisateurs.count();

        envoyer(fichier, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(60))
                .andExpect(jsonPath("$.importe").value(false))
                .andExpect(jsonPath("$.erreurs", hasSize(0)))
                .andExpect(jsonPath("$.etudiants", hasSize(60)))
                .andExpect(jsonPath("$.etudiants[0].ligne").value(2))
                .andExpect(jsonPath("$.etudiants[0].prenom").value("Prénom, 1"))
                .andExpect(jsonPath("$.etudiants[1].filiereNom").value("Génie logiciel"));
        assertThat(utilisateurs.count()).as("l'aperçu ne crée rien").isEqualTo(comptesAvant);

        long jetonsAvant = jetons.count();
        envoyer(fichier, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.importe").value(true))
                .andExpect(jsonPath("$.etudiants", hasSize(60)));
        assertThat(utilisateurs.count()).isEqualTo(comptesAvant + 60);
        assertThat(profils.existsByMatricule("GL-2026-060")).isTrue();
        assertThat(utilisateurs.findByEmail("etudiant07@insta.td").orElseThrow().getRole()).isEqualTo(Role.ETUDIANT);
        assertThat(jetons.count()).as("un lien d'activation par étudiant").isEqualTo(jetonsAvant + 60);
    }

    @Test
    void rapporteChaqueLigneEnErreurEtNeCreeRien() throws Exception {
        String csv = ENTETE
                + "Abakar;Idriss;idriss.abakar@insta.td;GL-2026-101;GL\n"        // 2 : valide
                + "Brahim;;;GL-2026-102;GL\n"                                    // 3 : prénom et e-mail manquants
                + "Djibrine;Zara;pas-une-adresse;GL-2026-103;GL\n"               // 4 : e-mail invalide
                + "Hissein;Fatimé;Idriss.Abakar@insta.td;GL-2026-104;GL\n"       // 5 : doublon de la ligne 2
                + "Moussa;Ali;ali.moussa@insta.td;GL-2026-105;GL\n"             // 6 : compte existant
                + "Oumar;Achta;achta.oumar@insta.td;gl-2025-001;GL\n"           // 7 : matricule déjà attribué
                + "Saleh;Kaltouma;kaltouma.saleh@insta.td;GL-2026-107;XX\n"     // 8 : filière inconnue
                + "Taha;Nour;nour.taha@insta.td;GL-2026-108;SI\n"               // 9 : filière désactivée
                + "Youssouf;Hawa;hawa.youssouf@insta.td;GL-2026-101;RT\n";      // 10 : matricule de la ligne 2
        long comptesAvant = utilisateurs.count();

        envoyer(csv.getBytes(StandardCharsets.UTF_8), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(9))
                .andExpect(jsonPath("$.importe").value(false))
                .andExpect(jsonPath("$.etudiants", hasSize(1)))
                .andExpect(jsonPath("$.erreurs", hasSize(8)))
                .andExpect(jsonPath("$.erreurs[0].ligne").value(3))
                .andExpect(jsonPath("$.erreurs[0].identite").value("Brahim"))
                .andExpect(jsonPath("$.erreurs[0].messages", hasSize(2)))
                .andExpect(jsonPath("$.erreurs[0].messages[0]").value("Prénom manquant."))
                .andExpect(jsonPath("$.erreurs[0].messages[1]").value("E-mail manquant."))
                .andExpect(jsonPath("$.erreurs[1].messages[0]").value(containsString("E-mail invalide")))
                .andExpect(jsonPath("$.erreurs[2].messages[0]").value(containsString("déjà présente à la ligne 2")))
                .andExpect(jsonPath("$.erreurs[3].messages[0]").value("Un compte utilise déjà l'adresse ali.moussa@insta.td."))
                .andExpect(jsonPath("$.erreurs[4].messages[0]").value("Le matricule GL-2025-001 est déjà attribué."))
                .andExpect(jsonPath("$.erreurs[5].messages[0]").value("Aucune filière active n'a le code « XX »."))
                .andExpect(jsonPath("$.erreurs[6].messages[0]").value("Aucune filière active n'a le code « SI »."))
                .andExpect(jsonPath("$.erreurs[7].messages[0]").value(containsString("déjà présent à la ligne 2")));
        assertThat(utilisateurs.count()).as("tout ou rien").isEqualTo(comptesAvant);
    }

    @Test
    void accepteUnFichierExcelAvecVirgulesEtEncodageWindows() throws Exception {
        String csv = "Matricule,Prénom,Nom,Filière,E-mail,Téléphone\r\n"
                + "GL-2026-201,Fatimé,Haroun,GL,fatime.haroun@insta.td,66000000\r\n"
                + ",,,,,\r\n"
                + "\r\n"
                + "GL-2026-202,Abdéramane,Hassan,RT,abderamane.hassan@insta.td,\r\n";
        envoyer(csv.getBytes(Charset.forName("windows-1252")), true).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(2))
                .andExpect(jsonPath("$.erreurs", hasSize(0)))
                .andExpect(jsonPath("$.etudiants[0].prenom").value("Fatimé"))
                .andExpect(jsonPath("$.etudiants[1].ligne").value(5))
                .andExpect(jsonPath("$.etudiants[1].prenom").value("Abdéramane"));
    }

    @Test
    void refuseUnFichierSansLesBonnesColonnes() throws Exception {
        envoyer("nom;prenom;courriel\nA;B;a@insta.td\n".getBytes(StandardCharsets.UTF_8), true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("Colonnes introuvables : matricule, filiere.")));
    }

    @Test
    void refuseUnFichierVideOuMalForme() throws Exception {
        envoyer(new byte[0], true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le fichier est vide."));
        envoyer(ENTETE.getBytes(StandardCharsets.UTF_8), true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("aucun étudiant")));
        envoyer((ENTETE + "A;\"B;c@insta.td;M1;GL\n").getBytes(StandardCharsets.UTF_8), true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Guillemet non fermé à partir de la ligne 2."));
    }

    @Test
    void estReserveALAdministrateur() throws Exception {
        mockMvc.perform(multipart("/api/admin/utilisateurs/import")
                        .file(new MockMultipartFile("fichier", "e.csv", "text/csv", ENTETE.getBytes()))
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_RESPONSABLE"))))
                .andExpect(status().isForbidden());
    }

    private ResultActions envoyer(byte[] contenu, boolean simulation) throws Exception {
        return mockMvc.perform(multipart("/api/admin/utilisateurs/import")
                .file(new MockMultipartFile("fichier", "etudiants.csv", "text/csv", contenu))
                .param("simulation", String.valueOf(simulation))
                .with(admin()));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(j -> j.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATEUR"));
    }
}
