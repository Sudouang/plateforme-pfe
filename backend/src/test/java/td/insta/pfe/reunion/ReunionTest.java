package td.insta.pfe.reunion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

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
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reunion.ReunionDtos.ReunionConsignee;
import td.insta.pfe.reunion.ReunionDtos.TacheAnnoncee;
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

/**
 * US-30 : l'encadrant consigne ses réunions avec le groupe (date, résumé, tâches à échéance
 * facultative), les corrige ou les supprime ; le groupe est prévenu à l'enregistrement ; le groupe
 * et l'encadrant voient les réunions et marquent les tâches faites.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class ReunionTest {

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
    private GroupeRepository groupes;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private ReunionRepository reunions;

    @Autowired
    private TacheReunionRepository taches;

    @Autowired
    private ApplicationEvents evenements;

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur fatime;
    private Utilisateur moussa;
    private Filiere rt;
    private AnneeUniversitaire annee;
    private Projet projet;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        ali = etudiant("Haggar", "Ali", "RT-001");
        fatime = etudiant("Ahmat", "Fatimé", "RT-002");
        moussa = etudiant("Youssouf", "Moussa", "RT-003");
        LocalDate debut = aujourdhui.minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                aujourdhui.plusDays(200)));
        annee = annees.findByActiveTrue().orElseThrow();
        Groupe binome = groupes.save(GroupesEssai.binome(annee, rt, ali, fatime));
        projet = projets.save(new Projet(binome, sujet("Supervision d'un réseau")));
    }

    @Test
    void lEncadrantConsigneUneReunionEtLeGroupeEstPrevenu() throws Exception {
        LocalDate date = aujourdhui.minusDays(2);
        consigner(hawa, date, "Plan du rapport validé.\nReste la conception.",
                tache(null, "Rédiger le cas d'utilisation « Connexion »", aujourdhui.plusDays(7)),
                tache(null, "Installer le banc de test", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.date").value(date.toString()))
                .andExpect(jsonPath("$.resume").value("Plan du rapport validé.\nReste la conception."))
                .andExpect(jsonPath("$.creePar").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.modifieLe").value(nullValue()))
                .andExpect(jsonPath("$.taches[*].libelle",
                        contains("Rédiger le cas d'utilisation « Connexion »", "Installer le banc de test")))
                .andExpect(jsonPath("$.taches[0].echeance").value(aujourdhui.plusDays(7).toString()))
                .andExpect(jsonPath("$.taches[1].echeance").value(nullValue()))
                .andExpect(jsonPath("$.taches[0].faite").value(false));

        assertThat(evenements.stream(ReunionConsignee.class))
                .extracting(ReunionConsignee::email, ReunionConsignee::encadrant, ReunionConsignee::date)
                .containsExactlyInAnyOrder(tuple("rt-001@insta.example", "Hawa Ahmat", date),
                        tuple("rt-002@insta.example", "Hawa Ahmat", date));
        assertThat(evenements.stream(ReunionConsignee.class).findFirst().orElseThrow().taches())
                .containsExactly(new TacheAnnoncee("Rédiger le cas d'utilisation « Connexion »",
                        aujourdhui.plusDays(7)), new TacheAnnoncee("Installer le banc de test", null));

        // Le groupe et l'encadrant voient la réunion ; la plus récente vient en premier.
        consigner(hawa, aujourdhui, "Point d'étape.").andExpect(status().isCreated());
        for (Utilisateur u : List.of(ali, fatime, hawa)) {
            mockMvc.perform(get("/api/reunions").with(role(u)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                    .andExpect(jsonPath("$.projets[0].titre").value("Supervision d'un réseau"))
                    .andExpect(jsonPath("$.projets[0].etudiants").value("Ali Haggar et Fatimé Ahmat"))
                    .andExpect(jsonPath("$.projets[0].encadrant").value("Hawa Ahmat"))
                    .andExpect(jsonPath("$.projets[0].reunions[*].resume",
                            contains("Point d'étape.", "Plan du rapport validé.\nReste la conception.")));
        }
        mockMvc.perform(get("/api/reunions").with(role(moussa))).andExpect(jsonPath("$.projets", hasSize(0)));
        mockMvc.perform(get("/api/reunions").with(role(responsable))).andExpect(jsonPath("$.projets", hasSize(0)));
    }

    @Test
    void lesTachesSeCochentParLeGroupeOuLEncadrant() throws Exception {
        Long id = idDe(consigner(hawa, aujourdhui.minusDays(10), "Revue de la conception.",
                tache(null, "Corriger le diagramme de classes", aujourdhui.minusDays(1)),
                tache(null, "Préparer la démonstration", aujourdhui.plusDays(5))));
        List<Long> ids = reunions.findById(id).orElseThrow().getTaches().stream().map(TacheReunion::getId).toList();

        mockMvc.perform(get("/api/reunions").with(role(ali)))
                .andExpect(jsonPath("$.projets[0].reunions[0].taches[*].enRetard", contains(true, false)));

        marquer(ali, ids.get(0), "true").andExpect(status().isOk())
                .andExpect(jsonPath("$.faite").value(true))
                .andExpect(jsonPath("$.faitePar").value("Ali Haggar"))
                .andExpect(jsonPath("$.enRetard").value(false));
        marquer(hawa, ids.get(1), "true").andExpect(jsonPath("$.faitePar").value("Hawa Ahmat"));
        marquer(fatime, ids.get(1), "false").andExpect(status().isOk())
                .andExpect(jsonPath("$.faite").value(false))
                .andExpect(jsonPath("$.faitePar").value(nullValue()))
                .andExpect(jsonPath("$.faiteLe").value(nullValue()));

        marquer(moussa, ids.get(0), "false").andExpect(status().isNotFound());
        marquer(responsable, ids.get(0), "false").andExpect(status().isNotFound());
        marquer(ali, 999_999L, "true").andExpect(status().isNotFound());
        marquer(ali, ids.get(0), "null").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Indiquez si la tâche est faite."));
        assertThat(taches.findById(ids.get(0)).orElseThrow().isFaite()).isTrue();
    }

    @Test
    void seulLEncadrantDuProjetConsigneCorrigeEtSupprime() throws Exception {
        Long id = idDe(consigner(hawa, aujourdhui, "Lancement."));
        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Adoum", "a.abakar@insta.example", "x",
                Role.ENSEIGNANT));
        Utilisateur admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));

        consigner(ali, aujourdhui, "Réunion entre nous.").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Seul l'encadrant du projet consigne ses réunions."));
        corriger(fatime, id, aujourdhui, "Autre résumé.").andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/reunions/" + id).with(role(ali))).andExpect(status().isForbidden());
        for (Utilisateur u : List.of(autre, responsable)) {
            consigner(u, aujourdhui, "Intrusion.").andExpect(status().isNotFound());
            corriger(u, id, aujourdhui, "Intrusion.").andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/reunions/" + id).with(role(u))).andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/api/reunions").with(role(admin))).andExpect(status().isForbidden());
        assertThat(reunions.findById(id).orElseThrow().getResume()).isEqualTo("Lancement.");
        assertThat(evenements.stream(ReunionConsignee.class)).hasSize(2);
    }

    @Test
    void laCorrectionGardeLEtatDesTachesConserveesSansNouveauCourriel() throws Exception {
        Long id = idDe(consigner(hawa, aujourdhui.minusDays(3), "Premier jet.",
                tache(null, "Lire la documentation", null), tache(null, "Tâche abandonnée", null)));
        List<Long> ids = reunions.findById(id).orElseThrow().getTaches().stream().map(TacheReunion::getId).toList();
        marquer(ali, ids.get(0), "true").andExpect(status().isOk());

        corriger(hawa, id, aujourdhui.minusDays(4), "Résumé corrigé.",
                tache(null, "Nouvelle tâche", aujourdhui.plusDays(3)),
                tache(ids.get(0), "Lire la documentation SNMP", aujourdhui.plusDays(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(aujourdhui.minusDays(4).toString()))
                .andExpect(jsonPath("$.resume").value("Résumé corrigé."))
                .andExpect(jsonPath("$.modifieLe").isNotEmpty())
                .andExpect(jsonPath("$.taches[*].libelle", contains("Nouvelle tâche", "Lire la documentation SNMP")))
                .andExpect(jsonPath("$.taches[*].faite", contains(false, true)))
                .andExpect(jsonPath("$.taches[1].id").value(ids.get(0)))
                .andExpect(jsonPath("$.taches[1].faitePar").value("Ali Haggar"));
        assertThat(taches.existsById(ids.get(1))).isFalse();
        assertThat(evenements.stream(ReunionConsignee.class)).hasSize(2);

        corriger(hawa, id, aujourdhui, "Encore.", tache(ids.get(1), "Revenue", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Tâche introuvable dans cette réunion."));
        corriger(hawa, id, aujourdhui, "Encore.", tache(ids.get(0), "Une", null), tache(ids.get(0), "Deux", null))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lEncadrantSupprimeUneReunionEtSesTaches() throws Exception {
        Long id = idDe(consigner(hawa, aujourdhui, "À supprimer.", tache(null, "Une tâche", null)));

        mockMvc.perform(delete("/api/reunions/" + id).with(role(hawa))).andExpect(status().isNoContent());

        assertThat(reunions.count()).isZero();
        assertThat(taches.count()).isZero();
        mockMvc.perform(get("/api/reunions").with(role(ali)))
                .andExpect(jsonPath("$.projets[0].reunions", hasSize(0)));
        mockMvc.perform(delete("/api/reunions/" + id).with(role(hawa))).andExpect(status().isNotFound());
    }

    @Test
    void lesSaisiesSontControlees() throws Exception {
        LocalDate hier = aujourdhui.minusDays(1);
        attendreRefus(consigner(hawa, null, "Résumé."), "Indiquez la date de la réunion.");
        attendreRefus(consigner(hawa, aujourdhui.plusDays(1), "Résumé."),
                "Une réunion se consigne une fois tenue : sa date ne peut pas être à venir.");
        attendreRefus(consigner(hawa, annee.getDateDebut().minusDays(1), "Résumé."),
                "La réunion doit dater de l'année universitaire " + annee.getLibelle() + ".");
        attendreRefus(consigner(hawa, hier, "   "), "Résumez la réunion.");
        attendreRefus(consigner(hawa, hier, "x".repeat(ReunionService.RESUME_MAX + 1)),
                "Le résumé dépasse 4000 caractères.");
        String[] trop = IntStream.rangeClosed(1, ReunionService.TACHES_MAX + 1)
                .mapToObj(i -> tache(null, "Tâche " + i, null)).toArray(String[]::new);
        attendreRefus(consigner(hawa, hier, "Résumé.", trop), "Une réunion compte au plus 20 tâches.");
        attendreRefus(consigner(hawa, hier, "Résumé.", tache(null, " ", null)), "Chaque tâche a besoin d'un libellé.");
        attendreRefus(consigner(hawa, hier, "Résumé.", tache(null, "y".repeat(ReunionService.LIBELLE_MAX + 1), null)),
                "Le libellé d'une tâche dépasse 300 caractères.");
        attendreRefus(consigner(hawa, hier, "Résumé.", tache(null, "Rendre", hier.minusDays(1))),
                "L'échéance de « Rendre » précède la réunion.");
        attendreRefus(consigner(hawa, hier, "Résumé.", tache(null, "Rendre", annee.getDateFin().plusDays(1))),
                "L'échéance de « Rendre » dépasse la fin de l'année universitaire.");
        assertThat(reunions.count()).isZero();
        assertThat(evenements.stream(ReunionConsignee.class)).isEmpty();

        // Le résumé et les libellés sont débarrassés des espaces de bord ; 20 tâches passent.
        String[] vingt = IntStream.rangeClosed(1, ReunionService.TACHES_MAX)
                .mapToObj(i -> tache(null, "  Tâche " + i + "  ", hier)).toArray(String[]::new);
        consigner(hawa, hier, "  Résumé.  ", vingt).andExpect(status().isCreated())
                .andExpect(jsonPath("$.resume").value("Résumé."))
                .andExpect(jsonPath("$.taches", hasSize(20)))
                .andExpect(jsonPath("$.taches[0].libelle").value("Tâche 1"));
    }

    @Test
    void lesReunionsDUneAnneeCloseSontFigees() throws Exception {
        Long id = idDe(consigner(hawa, aujourdhui, "Dernière réunion.", tache(null, "Rendre le rapport", null)));
        Long tache = reunions.findById(id).orElseThrow().getTaches().getFirst().getId();
        LocalDate debut = annee.getDateFin().plusDays(1);
        anneeService.activer(anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1),
                debut, debut.plusYears(1).minusDays(1))).id());
        String close = "Ce projet appartient à une année universitaire close.";

        consigner(hawa, aujourdhui, "Trop tard.").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(close));
        corriger(hawa, id, aujourdhui, "Trop tard.").andExpect(status().isConflict());
        mockMvc.perform(delete("/api/reunions/" + id).with(role(hawa))).andExpect(status().isConflict());
        marquer(ali, tache, "true").andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(close));
        assertThat(reunions.count()).isEqualTo(1);
    }

    private static void attendreRefus(ResultActions r, String message) throws Exception {
        r.andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(message));
    }

    private ResultActions consigner(Utilisateur u, LocalDate date, String resume, String... lignes)
            throws Exception {
        return mockMvc.perform(post("/api/reunions/projets/" + projet.getId()).with(role(u))
                .contentType(MediaType.APPLICATION_JSON).content(corps(date, resume, lignes)));
    }

    private ResultActions corriger(Utilisateur u, Long id, LocalDate date, String resume, String... lignes)
            throws Exception {
        return mockMvc.perform(put("/api/reunions/" + id).with(role(u))
                .contentType(MediaType.APPLICATION_JSON).content(corps(date, resume, lignes)));
    }

    private ResultActions marquer(Utilisateur u, Long tacheId, String faite) throws Exception {
        return mockMvc.perform(put("/api/reunions/taches/" + tacheId).with(role(u))
                .contentType(MediaType.APPLICATION_JSON).content("{\"faite\":" + faite + "}"));
    }

    private static Long idDe(ResultActions r) throws Exception {
        String json = r.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private static String corps(LocalDate date, String resume, String... lignes) {
        return "{\"date\":" + texte(date) + ",\"resume\":\"" + resume.replace("\n", "\\n") + "\",\"taches\":["
                + String.join(",", lignes) + "]}";
    }

    private static String tache(Long id, String libelle, LocalDate echeance) {
        return "{\"id\":" + id + ",\"libelle\":\"" + libelle + "\",\"echeance\":" + texte(echeance) + "}";
    }

    private static String texte(LocalDate date) {
        return date == null ? "null" : "\"" + date + "\"";
    }

    private Sujet sujet(String titre) {
        Sujet s = new Sujet(hawa, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return sujets.save(s);
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, rt));
        return u;
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }
}
