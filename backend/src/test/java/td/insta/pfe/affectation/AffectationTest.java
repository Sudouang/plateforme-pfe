package td.insta.pfe.affectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.InvitationRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.MoyenneEtudiantRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.CalendrierVoeux;
import td.insta.pfe.voeu.CalendrierVoeuxRepository;

/**
 * US-23 : une fois les vœux clos, le responsable lance l'affectation de sa filière. Les groupes
 * passent par ordre de mérite et reçoivent leur meilleur vœu libre, dans la limite de la capacité
 * des enseignants comptée sur toutes les filières ; un sujet d'entreprise n'a pas de limite.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AffectationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private ProfilEtudiantRepository profils;

    @Autowired
    private ProfilEnseignantRepository enseignants;

    @Autowired
    private MoyenneEtudiantRepository moyennes;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private CalendrierVoeuxRepository calendriers;

    @Autowired
    private InvitationRepository invitations;

    @Autowired
    private CampagneAffectationRepository campagnes;

    private Utilisateur responsable;
    private Utilisateur admin;
    private Departement gi;
    private Filiere gl;
    private Filiere rt;
    private AnneeUniversitaire annee;
    private Utilisateur hawa;
    private Utilisateur moussa;
    private Utilisateur nour;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Insta", "Admin", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, responsable));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null));
        hawa = enseignant("Ahmat", "Hawa", 2);
        moussa = enseignant("Idriss", "Moussa", 5);
        nour = utilisateurs.save(new Utilisateur("Hissein", "Nour", "n.hissein@entreprise.example", "x",
                Role.ENCADRANT_EXTERNE));
        // Une année en cours aujourd'hui, pour que les dates limites relatives à aujourd'hui y tombent.
        int an = Fuseau.aujourdhui().getYear();
        anneeService.creer(new DemandeAnnee(an + "-" + (an + 1), LocalDate.of(an, 1, 1),
                Fuseau.aujourdhui().plusMonths(6)));
        annee = annees.findByActiveTrue().orElseThrow();
    }

    @Test
    void lAffectationAttendQueLesVoeuxSoientClosEtLesMoyennesSaisies() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Long s1 = sujet(hawa, "Gestion de stock", 1, gl);
        lancer(gl).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Fixez d'abord la date limite des vœux de GL : l'affectation se lance une fois les vœux clos."));

        ouvrir(gl);
        lancer(gl).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Les vœux de GL sont ouverts "
                        + "jusqu'au ")));

        clore(gl);
        lancer(gl).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Aucun groupe de GL n'a classé de sujets : rien à affecter."));

        ouvrir(gl);
        voeux(ali, s1);
        for (int i = 2; i <= 8; i++) {
            voeux(etudiant("Zakaria", "Élève " + i, "GL-00" + i, gl), s1);
        }
        clore(gl);
        mockMvc.perform(get("/api/affectations/" + gl.getId()).with(role(responsable)))
                .andExpect(jsonPath("$.moyennesManquantes.length()").value(8))
                .andExpect(jsonPath("$.lancement", nullValue()));
        lancer(gl).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "8 étudiants ayant formulé des vœux n'ont pas de moyenne : Ali Saleh, Élève 2 Zakaria, "
                        + "Élève 3 Zakaria, Élève 4 Zakaria, Élève 5 Zakaria et 3 autres. Saisissez-les ou "
                        + "importez-les avant de lancer l'affectation."));
        assertThat(AffectationService.messageManquantes(List.of(new AffectationDtos.Etudiant("Ali Saleh", "GL-001"))))
                .isEqualTo("Un étudiant ayant formulé des vœux n'a pas de moyenne : Ali Saleh. Saisissez-la ou "
                        + "importez-la avant de lancer l'affectation.");
    }

    @Test
    void lesGroupesPassentParOrdreDeMeriteDansLaLimiteDesEncadrants() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Utilisateur fatime = etudiant("Haroun", "Fatimé", "GL-002", gl);
        Utilisateur khadidja = etudiant("Mahamat", "Khadidja", "GL-003", gl);
        Utilisateur issa = etudiant("Abakar", "Issa", "GL-004", gl);
        Utilisateur zara = etudiant("Djibrine", "Zara", "GL-005", gl);
        etudiant("Yaya", "Ousmane", "GL-006", gl);
        Utilisateur rachid = etudiant("Adoum", "Rachid", "RT-001", rt);
        Long stock = sujet(hawa, "Gestion de stock", 1, gl);
        Long biblio = sujet(hawa, "Bibliothèque numérique", 1, gl);
        Long chatbot = sujet(hawa, "Chatbot d'orientation", 1, gl);
        Long paie = sujet(nour, "Logiciel de paie", 1, gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 2, gl);
        Long supervision = sujet(hawa, "Supervision réseau", 1, rt);
        ouvrir(gl);
        ouvrir(rt);
        former(issa, zara);
        voeux(ali, stock, biblio);
        voeux(fatime, stock, biblio, chatbot);
        voeux(khadidja, stock, biblio, chatbot, paie);
        voeux(issa, covoit);
        voeux(rachid, supervision);
        moyenne(ali, "16");
        moyenne(fatime, "14");
        moyenne(khadidja, "14");
        moyenne(issa, "15");
        moyenne(zara, "12");
        moyenne(rachid, "11");
        clore(gl);
        clore(rt);

        // RT d'abord : Hawa encadre déjà un projet, il ne lui reste qu'une place pour GL.
        mockMvc.perform(post("/api/affectations/" + rt.getId() + "/lancement").with(role(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[0].sujet.titre").value("Supervision réseau"));

        lancer(gl).andExpect(status().isOk())
                .andExpect(jsonPath("$.voeuxClos").value(true))
                .andExpect(jsonPath("$.groupesAvecVoeux").value(4))
                .andExpect(jsonPath("$.moyennesManquantes", empty()))
                .andExpect(jsonPath("$.lancement.lanceePar").value("Brahim Oumar"))
                .andExpect(jsonPath("$.lancement.graine", notNullValue()))
                .andExpect(jsonPath("$.lignes[*].ordre", contains(1, 2, 3, 4)))
                .andExpect(jsonPath("$.lignes[0].membres[0].nom").value("Ali Saleh"))
                .andExpect(jsonPath("$.lignes[0].moyenne").value(16.0))
                .andExpect(jsonPath("$.lignes[0].sujet.titre").value("Gestion de stock"))
                .andExpect(jsonPath("$.lignes[0].sujet.encadrant").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.lignes[0].rangVoeu").value(1))
                .andExpect(jsonPath("$.lignes[0].nbVoeux").value(2))
                // Le binôme vaut la moyenne de ses deux membres : (15 + 12) / 2.
                .andExpect(jsonPath("$.lignes[3].membres[*].nom",
                        containsInAnyOrder("Issa Abakar", "Zara Djibrine")))
                .andExpect(jsonPath("$.lignes[3].moyenne").value(13.5))
                .andExpect(jsonPath("$.sansVoeux[*].membres[0].nom", contains("Ousmane Yaya")))
                // US-25 : 2 groupes sur 4 ont leur 1er vœu, Khadidja son 4e, Fatimé rien ; 4 étudiants sur 6 pourvus.
                .andExpect(jsonPath("$.statistiques.groupesAvecVoeux").value(4))
                .andExpect(jsonPath("$.statistiques.parRang", contains(2, 0, 0, 1, 0)))
                .andExpect(jsonPath("$.statistiques.horsVoeux").value(0))
                .andExpect(jsonPath("$.statistiques.sansSujet").value(1))
                .andExpect(jsonPath("$.statistiques.tauxPremierVoeu").value(50))
                .andExpect(jsonPath("$.statistiques.etudiants").value(6))
                .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(4));
        String json = resultat(gl);
        // Fatimé et Khadidja, ex aequo à 14, passent dans l'ordre du tirage ; Hawa n'a plus de place :
        // Fatimé n'obtient rien, Khadidja obtient le sujet d'entreprise, son 4e vœu.
        assertThat(ligneDe(json, "Fatimé Haroun")).contains("\"sujet\":null");
        assertThat(ligneDe(json, "Khadidja Mahamat")).contains("Logiciel de paie").contains("\"rangVoeu\":4");
        assertThat(ligneDe(json, "Issa Abakar")).contains("Plateforme de covoiturage").contains("\"rangVoeu\":1");

        mockMvc.perform(get("/api/affectations").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL")))
                .andExpect(jsonPath("$.filieres[0].voeuxClos").value(true))
                .andExpect(jsonPath("$.filieres[0].groupesAvecVoeux").value(4))
                .andExpect(jsonPath("$.filieres[0].lanceeLe", notNullValue()))
                .andExpect(jsonPath("$.filieres[0].affectes").value(3))
                .andExpect(jsonPath("$.filieres[0].nonAffectes").value(1))
                .andExpect(jsonPath("$.filieres[0].tauxPremierVoeu").value(50))
                .andExpect(jsonPath("$.filieres[0].etudiantsNonAffectes").value(2));

        // Relancer remplace le résultat ; rouvrir les vœux l'efface.
        lancer(gl).andExpect(status().isOk());
        assertThat(campagnes.findAll()).hasSize(2);
        mockMvc.perform(put("/api/calendrier-voeux/" + gl.getId()).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dateLimite\":\"" + Fuseau.aujourdhui().plusDays(3) + "\"}"))
                .andExpect(status().isOk());
        assertThat(campagnes.findAll()).singleElement()
                .satisfies(c -> assertThat(c.getFiliere().getId()).isEqualTo(rt.getId()));
        mockMvc.perform(get("/api/affectations/" + gl.getId()).with(role(responsable)))
                .andExpect(jsonPath("$.lancement", nullValue()))
                .andExpect(jsonPath("$.statistiques", nullValue()))
                .andExpect(jsonPath("$.lignes", empty()));
        mockMvc.perform(get("/api/affectations").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].tauxPremierVoeu", nullValue()))
                .andExpect(jsonPath("$.filieres[0].etudiantsNonAffectes", nullValue()));
    }

    @Test
    void soixanteGroupesSontAffectesEnMoinsDeCinqSecondes() throws Exception {
        List<Long> offre = new ArrayList<>();
        Utilisateur[] encadrants = {hawa, moussa, enseignant("Mahamat", "Saleh", 8), enseignant("Ali", "Fanta", 8),
            enseignant("Hassan", "Achta", 8), enseignant("Deby", "Amine", 8), enseignant("Koulamallah", "Mariam", 8),
            enseignant("Nadjo", "Hamid", 8)};
        for (int s = 0; s < 70; s++) {
            offre.add(sujet(encadrants[s % encadrants.length], "Sujet n° " + s, 1, gl));
        }
        ouvrir(gl);
        for (int g = 0; g < 60; g++) {
            Utilisateur e = etudiant("Étudiant", "N" + g, String.format("GL-%03d", g), gl);
            voeux(e, offre.get(g % 70), offre.get((g + 11) % 70), offre.get((g + 23) % 70), offre.get((g + 37) % 70),
                    offre.get((g + 51) % 70));
            moyenne(e, String.valueOf(8 + g % 12));
        }
        clore(gl);

        long debut = System.nanoTime();
        lancer(gl).andExpect(status().isOk()).andExpect(jsonPath("$.lignes.length()").value(60));
        long ms = (System.nanoTime() - debut) / 1_000_000;

        assertThat(ms).isLessThan(5_000);
        CampagneAffectation c = campagnes.findAll().getFirst();
        assertThat(c.getDureeMs()).isLessThan(5_000);
        assertThat(c.getGraine()).isBetween(0L, AffectationService.GRAINE_MAX - 1);
        List<Affectation> obtenues = c.getAffectations().stream().filter(a -> a.getSujet() != null).toList();
        assertThat(obtenues).extracting(a -> a.getSujet().getId()).doesNotHaveDuplicates();
        assertThat(obtenues.stream().collect(Collectors.groupingBy(a -> a.getSujet().getAuteur().getId(),
                Collectors.counting())).get(hawa.getId())).isLessThanOrEqualTo(2L);
    }

    @Test
    void seulsLeResponsableDeLaFiliereEtLAdministrateurLancentLAffectation() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Abdel", "a.abakar@insta.example", "x",
                Role.RESPONSABLE));
        filieres.save(new Filiere("ER", "Énergies renouvelables", Niveau.LICENCE, gi, autre));
        mockMvc.perform(post("/api/affectations/" + gl.getId() + "/lancement").with(role(autre)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/affectations/" + gl.getId()).with(role(autre))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/affectations").with(role(ali))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/affectations/" + gl.getId() + "/lancement").with(role(ali)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/affectations").with(role(admin)))
                .andExpect(jsonPath("$.filieres[*].code", containsInAnyOrder("GL", "RT", "ER")));
    }

    // ---------- Outils ----------

    private String resultat(Filiere f) throws Exception {
        return mockMvc.perform(get("/api/affectations/" + f.getId()).with(role(responsable)))
                .andReturn().getResponse().getContentAsString();
    }

    /** La ligne du résultat (en JSON) où figure cet étudiant. */
    private static String ligneDe(String json, String nom) {
        int i = json.indexOf("\"nom\":\"" + nom + "\"");
        int debut = json.lastIndexOf("{\"ordre\"", i);
        int fin = json.indexOf("{\"ordre\"", i);
        return json.substring(debut, fin < 0 ? json.indexOf("],\"sansVoeux\"") : fin);
    }

    private ResultActions lancer(Filiere f) throws Exception {
        return mockMvc.perform(post("/api/affectations/" + f.getId() + "/lancement").with(role(responsable)));
    }

    private void ouvrir(Filiere f) {
        remplacerCalendrier(f, Fuseau.aujourdhui().plusDays(5));
    }

    private void clore(Filiere f) {
        remplacerCalendrier(f, Fuseau.aujourdhui().minusDays(1));
    }

    private void remplacerCalendrier(Filiere f, LocalDate date) {
        calendriers.findByFiliereIdAndAnneeId(f.getId(), annee.getId()).ifPresent(c -> {
            calendriers.delete(c);
            calendriers.flush();
        });
        calendriers.saveAndFlush(new CalendrierVoeux(f, annee, date, responsable));
    }

    private void voeux(Utilisateur etudiant, Long... ids) throws Exception {
        String liste = java.util.Arrays.stream(ids).map(String::valueOf).collect(Collectors.joining(","));
        mockMvc.perform(put("/api/voeux").with(role(etudiant)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":null,\"sujets\":[" + liste + "]}")).andExpect(status().isOk());
    }

    private void former(Utilisateur auteur, Utilisateur invite) throws Exception {
        mockMvc.perform(post("/api/binome/invitation").with(role(auteur))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + invite.getId() + "}"))
                .andExpect(status().isOk());
        Long id = invitations.recues(invite.getId(), annee.getId()).getFirst().getId();
        mockMvc.perform(post("/api/binome/invitations/" + id + "/acceptation").with(role(invite)))
                .andExpect(status().isOk());
    }

    private void moyenne(Utilisateur etudiant, String valeur) {
        moyennes.save(new MoyenneEtudiant(etudiant.getId(), annee.getId(), new BigDecimal(valeur), responsable));
    }

    private Utilisateur enseignant(String nom, String prenom, int capacite) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                (prenom + "." + nom).toLowerCase() + "@insta.example", "x", Role.ENSEIGNANT));
        enseignants.save(new ProfilEnseignant(u, null, gi, capacite));
        return u;
    }

    private Long sujet(Utilisateur auteur, String titre, int nb, Filiere filiere) {
        Sujet s = new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Génie logiciel", nb, List.of(filiere), List.of("Java")));
        s.soumettre();
        s.valider(responsable);
        return sujets.save(s).getId();
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule, Filiere filiere) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, filiere));
        return u;
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
