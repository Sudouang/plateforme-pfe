package td.insta.pfe.voeu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeInterdit;
import td.insta.pfe.binome.BinomeInterditRepository;
import td.insta.pfe.binome.InvitationRepository;
import td.insta.pfe.commun.Fuseau;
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
import td.insta.pfe.voeu.VoeuxService.VoeuxModifies;

/**
 * US-22 : chaque groupe classe de 1 à 5 sujets de sa filière et de sa taille, jusqu'à la date
 * limite fixée par le responsable ; les vœux sont verrouillés ensuite. Un binôme partage sa liste.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class VoeuxTest {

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
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private CalendrierVoeuxRepository calendriers;

    @Autowired
    private ListeVoeuxRepository listes;

    @Autowired
    private InvitationRepository invitations;

    @Autowired
    private BinomeInterditRepository interdits;

    @Autowired
    private ApplicationEvents evenements;

    private Utilisateur responsable;
    private Filiere gl;
    private Utilisateur fatime;
    private Utilisateur brahim;
    private AnneeUniversitaire annee;
    private String libelle;
    /** Sujets validés en GL : cinq pour un étudiant seul, deux pour un binôme. */
    private List<Long> seuls;
    private Long duoA;
    private Long duoB;
    private Long horsFiliere;
    private Long brouillon;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        Utilisateur enseignant = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x",
                Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, responsable));
        Filiere rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, null));
        fatime = etudiant("Haroun", "Fatimé", "GL-001");
        brahim = etudiant("Abakar", "Brahim", "GL-002");
        // Une année en cours aujourd'hui, pour que les dates limites relatives à aujourd'hui y tombent.
        int an = Fuseau.aujourdhui().getYear();
        libelle = an + "-" + (an + 1);
        anneeService.creer(new DemandeAnnee(libelle, LocalDate.of(an, 1, 1), Fuseau.aujourdhui().plusMonths(6)));
        annee = annees.findByActiveTrue().orElseThrow();
        seuls = List.of("Application de gestion de stock", "Bibliothèque numérique", "Chatbot d'orientation",
                "Dossier médical partagé", "Emploi du temps automatique", "Forum des anciens").stream()
                .map(t -> sujet(enseignant, t, 1, List.of(gl), true)).collect(Collectors.toList());
        duoA = sujet(enseignant, "Plateforme de covoiturage", 2, List.of(gl), true);
        duoB = sujet(enseignant, "Suivi des stages", 2, List.of(gl, rt), true);
        horsFiliere = sujet(enseignant, "Supervision réseau", 1, List.of(rt), true);
        brouillon = sujet(enseignant, "Brouillon", 1, List.of(gl), false);
    }

    @Test
    void lesVoeuxNOuvrentQuAvecLaDateLimite() throws Exception {
        mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", fatime)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(libelle))
                .andExpect(jsonPath("$.filiere").value("GL"))
                .andExpect(jsonPath("$.dateLimite", nullValue()))
                .andExpect(jsonPath("$.ouverts").value(false))
                .andExpect(jsonPath("$.taille").value(1))
                .andExpect(jsonPath("$.voeux", empty()))
                .andExpect(jsonPath("$.proposables[*].titre", contains("Application de gestion de stock",
                        "Bibliothèque numérique", "Chatbot d'orientation", "Dossier médical partagé",
                        "Emploi du temps automatique", "Forum des anciens")));
        enregistrer(fatime, null, seuls.get(0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La date limite des vœux n'est pas encore fixée pour la "
                        + "filière GL : les vœux ne sont pas encore ouverts."));
    }

    @Test
    void leResponsableFixeLaDateLimiteDeSaFiliere() throws Exception {
        LocalDate dans10Jours = Fuseau.aujourdhui().plusDays(10);
        mockMvc.perform(get("/api/calendrier-voeux").with(role("RESPONSABLE", responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[*].code", contains("GL")))
                .andExpect(jsonPath("$.filieres[0].dateLimite", nullValue()))
                .andExpect(jsonPath("$.filieres[0].ouverts").value(false));
        fixer(responsable, gl, Fuseau.aujourdhui().minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La date limite ne peut pas être déjà passée."));
        fixer(responsable, gl, annee.getDateFin().plusDays(1)).andExpect(status().isBadRequest());
        fixer(responsable, gl, null).andExpect(status().isBadRequest());
        fixer(responsable, gl, dans10Jours)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateLimite").value(dans10Jours.toString()))
                .andExpect(jsonPath("$.decideur").value("Brahim Oumar"))
                .andExpect(jsonPath("$.ouverts").value(true))
                .andExpect(jsonPath("$.groupesAvecVoeux").value(0));
        // Aujourd'hui compte encore : les vœux ferment à la fin du jour.
        fixer(responsable, gl, Fuseau.aujourdhui()).andExpect(jsonPath("$.ouverts").value(true));
        assertThat(calendriers.findAll()).hasSize(1);

        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Abdel", "a.abakar@insta.example", "x",
                Role.RESPONSABLE));
        fixer(autre, gl, dans10Jours).andExpect(status().isConflict());
        mockMvc.perform(get("/api/calendrier-voeux").with(role("ETUDIANT", fatime))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/voeux").with(role("RESPONSABLE", responsable))).andExpect(status().isForbidden());
    }

    @Test
    void lEtudiantSeulClasseJusquACinqSujetsDeSaTaille() throws Exception {
        ouvrir();
        enregistrer(fatime, null, seuls.get(2), seuls.get(0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ouverts").value(true))
                .andExpect(jsonPath("$.voeux[*].rang", contains(1, 2)))
                .andExpect(jsonPath("$.voeux[*].sujet.titre", contains("Chatbot d'orientation",
                        "Application de gestion de stock")))
                .andExpect(jsonPath("$.voeux[0].sujet.encadrant").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.modifiePar").value("Fatimé Haroun"))
                .andExpect(jsonPath("$.camarade", nullValue()));
        long version = version(fatime);

        // Réordonner, ajouter : la liste est remplacée en entier.
        enregistrer(fatime, version, seuls.get(0), seuls.get(2), seuls.get(1), seuls.get(3), seuls.get(4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voeux[*].sujet.id", contains(seuls.get(0).intValue(),
                        seuls.get(2).intValue(), seuls.get(1).intValue(), seuls.get(3).intValue(),
                        seuls.get(4).intValue())));
        long nouvelle = version(fatime);
        assertThat(nouvelle).isGreaterThan(version);

        enregistrer(fatime, version, seuls.get(0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Vos vœux ont été modifiés depuis un autre onglet : rechargez la page avant d'enregistrer."));
        enregistrer(fatime, nouvelle, seuls.toArray(Long[]::new))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Vous pouvez classer au plus 5 sujets."));
        enregistrer(fatime, nouvelle)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Classez au moins un sujet."));
        enregistrer(fatime, nouvelle, seuls.get(0), seuls.get(0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Un même sujet ne peut figurer qu'une fois dans vos vœux."));
        for (Long interdit : List.of(duoA, horsFiliere, brouillon, 999_999L)) {
            enregistrer(fatime, nouvelle, seuls.get(0), interdit)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Un des sujets choisis ne peut pas figurer dans vos vœux : "
                            + "il n'est pas ouvert à votre filière cette année ou il n'est pas prévu pour un "
                            + "étudiant seul."));
        }
        assertThat(version(fatime)).isEqualTo(nouvelle);
        mockMvc.perform(get("/api/calendrier-voeux").with(role("RESPONSABLE", responsable)))
                .andExpect(jsonPath("$.filieres[0].groupesAvecVoeux").value(1));
    }

    @Test
    void unBinomePartageSaListeEtLAutreEstPrevenu() throws Exception {
        ouvrir();
        former(fatime, brahim);
        mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", brahim)))
                .andExpect(jsonPath("$.taille").value(2))
                .andExpect(jsonPath("$.camarade").value("Fatimé Haroun"))
                .andExpect(jsonPath("$.proposables[*].titre", contains("Plateforme de covoiturage",
                        "Suivi des stages")));

        enregistrer(fatime, null, duoB, duoA).andExpect(status().isOk());
        assertThat(evenements.stream(VoeuxModifies.class)).singleElement().satisfies(m -> {
            assertThat(m.email()).isEqualTo(brahim.getEmail());
            assertThat(m.prenom()).isEqualTo("Brahim");
            assertThat(m.auteur()).isEqualTo("Fatimé Haroun");
            assertThat(m.titres()).containsExactly("Suivi des stages", "Plateforme de covoiturage");
        });
        mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", brahim)))
                .andExpect(jsonPath("$.voeux[*].sujet.titre", contains("Suivi des stages",
                        "Plateforme de covoiturage")))
                .andExpect(jsonPath("$.modifiePar").value("Fatimé Haroun"));
        // Brahim avait ouvert la page avant la modification de Fatimé.
        enregistrer(brahim, null, duoA)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Fatimé Haroun vient de modifier vos vœux : vérifiez la nouvelle liste avant d'enregistrer."));
        enregistrer(brahim, version(brahim), seuls.get(0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.endsWith("prévu pour un binôme.")));
    }

    @Test
    void formerUnBinomeEffaceLesVoeuxDesDeux() throws Exception {
        ouvrir();
        enregistrer(fatime, null, seuls.get(0)).andExpect(status().isOk());
        long versionFatime = version(fatime);
        enregistrer(brahim, null, seuls.get(1)).andExpect(status().isOk());
        assertThat(listes.findAll()).hasSize(2);

        former(fatime, brahim);

        assertThat(listes.findAll()).isEmpty();
        mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", fatime)))
                .andExpect(jsonPath("$.voeux", empty()))
                .andExpect(jsonPath("$.version", nullValue()))
                .andExpect(jsonPath("$.taille").value(2));
        enregistrer(fatime, versionFatime, duoA)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Votre groupe a changé depuis que vous avez ouvert la page et "
                        + "vos vœux ont été effacés : classez à nouveau vos sujets."));
    }

    @Test
    void apresLaDateLimiteVoeuxEtBinomesSontFiges() throws Exception {
        ouvrir();
        enregistrer(fatime, null, seuls.get(0)).andExpect(status().isOk());
        CalendrierVoeux c = calendriers.findByFiliereIdAndAnneeId(gl.getId(), annee.getId()).orElseThrow();
        c.fixer(Fuseau.aujourdhui().minusDays(1), responsable);
        calendriers.flush();

        mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", fatime)))
                .andExpect(jsonPath("$.ouverts").value(false))
                .andExpect(jsonPath("$.voeux[*].sujet.id", contains(seuls.get(0).intValue())));
        enregistrer(fatime, version(fatime), seuls.get(1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.endsWith(
                        "est passée : vos vœux sont verrouillés.")));
        mockMvc.perform(post("/api/binome/invitation").with(role("ETUDIANT", fatime))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + brahim.getId() + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.endsWith(
                        "est passée : les binômes ne peuvent plus être formés.")));
    }

    @Test
    void uneInvitationEnvoyeeAvantLaDateLimiteNePeutPlusEtreAcceptee() throws Exception {
        ouvrir();
        mockMvc.perform(post("/api/binome/invitation").with(role("ETUDIANT", fatime))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + brahim.getId() + "}"))
                .andExpect(status().isOk());
        calendriers.findByFiliereIdAndAnneeId(gl.getId(), annee.getId()).orElseThrow()
                .fixer(Fuseau.aujourdhui().minusDays(1), responsable);
        calendriers.flush();
        Long id = invitations.recues(brahim.getId(), annee.getId()).getFirst().getId();
        mockMvc.perform(post("/api/binome/invitations/" + id + "/acceptation").with(role("ETUDIANT", brahim)))
                .andExpect(status().isConflict());
    }

    @Test
    void quandLaFiliereInterditLesBinomesLeSeulPeutClasserUnSujetPourDeux() throws Exception {
        ouvrir();
        interdits.save(new BinomeInterdit(gl, annee, responsable));
        mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", fatime)))
                .andExpect(jsonPath("$.proposables.length()").value(8));
        enregistrer(fatime, null, duoA, seuls.get(0)).andExpect(status().isOk());
    }

    // ---------- Outils ----------

    private void ouvrir() throws Exception {
        fixer(responsable, gl, Fuseau.aujourdhui().plusDays(10)).andExpect(status().isOk());
    }

    /** Fatimé invite Brahim, qui accepte. */
    private void former(Utilisateur auteur, Utilisateur invite) throws Exception {
        mockMvc.perform(post("/api/binome/invitation").with(role("ETUDIANT", auteur))
                .contentType(MediaType.APPLICATION_JSON).content("{\"etudiantId\":" + invite.getId() + "}"))
                .andExpect(status().isOk());
        Long id = invitations.recues(invite.getId(), annee.getId()).getFirst().getId();
        mockMvc.perform(post("/api/binome/invitations/" + id + "/acceptation").with(role("ETUDIANT", invite)))
                .andExpect(status().isOk());
    }

    private long version(Utilisateur etudiant) throws Exception {
        String json = mockMvc.perform(get("/api/voeux").with(role("ETUDIANT", etudiant)))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.version")).longValue();
    }

    private ResultActions enregistrer(Utilisateur etudiant, Long version, Long... sujetsClasses) throws Exception {
        String ids = java.util.Arrays.stream(sujetsClasses).map(String::valueOf).collect(Collectors.joining(","));
        return mockMvc.perform(put("/api/voeux").with(role("ETUDIANT", etudiant))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + version + ",\"sujets\":[" + ids + "]}"));
    }

    private ResultActions fixer(Utilisateur qui, Filiere filiere, LocalDate date) throws Exception {
        return mockMvc.perform(put("/api/calendrier-voeux/" + filiere.getId()).with(role(qui.getRole().name(), qui))
                .contentType(MediaType.APPLICATION_JSON)
                .content(date == null ? "{}" : "{\"dateLimite\":\"" + date + "\"}"));
    }

    private Long sujet(Utilisateur auteur, String titre, int nb, List<Filiere> visees, boolean valide) {
        Sujet s = new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Génie logiciel", nb, visees, List.of("Java")));
        if (valide) {
            s.soumettre();
            s.valider(responsable);
        }
        return sujets.save(s).getId();
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, gl));
        return u;
    }

    private static RequestPostProcessor role(String role, Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
