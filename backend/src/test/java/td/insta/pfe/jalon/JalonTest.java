package td.insta.pfe.jalon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.jalon.EvenementsJalons.Changement;
import td.insta.pfe.jalon.EvenementsJalons.LigneCalendrier;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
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
 * US-26 : le responsable de filière définit les jalons de l'année. Quatre jalons sont proposés ;
 * les dates tombent dans l'année et se suivent ; une date passée ne recule plus. Étudiants et
 * encadrants de la filière sont prévenus, et chaque projet de la filière suit ses jalons.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class JalonTest {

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
    private JalonRepository jalons;

    @Autowired
    private ApplicationEvents evenements;

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur admin;
    private Utilisateur hawa;
    private Filiere gl;
    private Filiere rt;
    private Utilisateur ali;
    private Utilisateur fatime;
    private AnneeUniversitaire annee;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        ali = etudiant("Haggar", "Ali", "RT-001", rt);
        fatime = etudiant("Ahmat", "Fatimé", "RT-002", rt);
        etudiant("Youssouf", "Moussa", "RT-003", rt).desactiver();
        etudiant("Idriss", "Zara", "GL-001", gl);
        // Une année qui contient aujourd'hui, quelle que soit la date du test.
        LocalDate debut = aujourdhui.minusDays(60);
        LocalDate fin = LocalDate.of(debut.getYear() + 1, 12, 31).isBefore(aujourdhui.plusDays(200))
                ? LocalDate.of(debut.getYear() + 1, 12, 31) : aujourdhui.plusDays(200);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut, fin));
        annee = annees.findByActiveTrue().orElseThrow();
    }

    @Test
    void leResponsableVoitSesFilieresAvecLesJalonsProposes() throws Exception {
        mockMvc.perform(get("/api/jalons").with(role("RESPONSABLE", responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                .andExpect(jsonPath("$.debutAnnee").value(annee.getDateDebut().toString()))
                .andExpect(jsonPath("$.proposes", contains("Cahier des charges", "Conception",
                        "Rapport intermédiaire", "Rapport final")))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].jalons", empty()))
                .andExpect(jsonPath("$.filieres[0].modifiePar", nullValue()));
        mockMvc.perform(get("/api/jalons").with(role("ADMINISTRATEUR", admin)))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL", "RT")));

        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Abdel", "a.abakar@insta.example", "x",
                Role.RESPONSABLE));
        mockMvc.perform(get("/api/jalons").with(role("RESPONSABLE", autre))).andExpect(status().isConflict());
        definir(responsable, gl, List.of(ligne(null, "Conception", 10))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/jalons").with(role("ETUDIANT", ali))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/jalons").with(role("ENSEIGNANT", hawa))).andExpect(status().isForbidden());
    }

    @Test
    void definirLesJalonsPrevientEtudiantsEtEncadrants() throws Exception {
        projet(ali, hawa, "Supervision d'un réseau");

        definir(responsable, rt, quatreJalons())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jalons[*].nom", contains("Cahier des charges", "Conception",
                        "Rapport intermédiaire", "Rapport final")))
                .andExpect(jsonPath("$.jalons[0].dateLimite").value(aujourdhui.plusDays(10).toString()))
                .andExpect(jsonPath("$.jalons[0].passe").value(false))
                .andExpect(jsonPath("$.projets").value(1))
                .andExpect(jsonPath("$.modifiePar").value("Brahim Oumar"));

        List<AvisJalons> avis = evenements.stream(AvisJalons.class).toList();
        // Ali et Fatimé (RT, actifs) et Hawa, qui encadre le projet d'Ali ; ni Moussa (inactif) ni Zara (GL).
        assertThat(avis).extracting(AvisJalons::email).containsExactlyInAnyOrder("rt-001@insta.example",
                "rt-002@insta.example", "h.ahmat@insta.example");
        assertThat(avis).allMatch(a -> a.premiere() && a.filiere().equals("RT") && a.supprimes().isEmpty()
                && a.calendrier().size() == 4);
        assertThat(avis).filteredOn(AvisJalons::encadrant).extracting(AvisJalons::prenom).containsExactly("Hawa");
    }

    @Test
    void lesDatesTombentDansLAnneeEtSeSuivent() throws Exception {
        definir(responsable, rt, List.of(ligneDate(null, "Conception", annee.getDateFin().plusDays(1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("doit tomber dans l'année " + annee.getLibelle())));
        definir(responsable, rt, List.of(ligne(null, "Conception", 20), ligne(null, "Rapport final", 20)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail",
                        containsString("« Rapport final » doit tomber après « Conception »")));
        definir(responsable, rt, List.of(ligne(null, "Rapport final", 30), ligne(null, "Conception", 20)))
                .andExpect(status().isBadRequest());
        definir(responsable, rt, List.of(ligne(null, "Conception", 10), ligne(null, "conception ", 20)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("Deux jalons portent le nom")));
        definir(responsable, rt, List.of(ligne(null, "Conception", -1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("est déjà passée")));
        definir(responsable, rt, List.of(ligne(null, "  ", 10))).andExpect(status().isBadRequest());
        List<Map<String, Object>> treize = new ArrayList<>();
        for (int i = 1; i <= JalonService.MAX + 1; i++) {
            treize.add(ligne(null, "Jalon " + i, i));
        }
        definir(responsable, rt, treize).andExpect(status().isBadRequest());

        Jalon ailleurs = jalons.save(new Jalon(gl, annee, "Conception", aujourdhui.plusDays(5), admin));
        definir(responsable, rt, List.of(ligne(ailleurs.getId(), "Conception", 10))).andExpect(status().isNotFound());
        assertThat(evenements.stream(AvisJalons.class)).isEmpty();
    }

    @Test
    void modifierLesJalonsSignaleCeQuiChange() throws Exception {
        // Un jalon déjà échu reste tel quel, mais ne peut pas être avancé à une autre date passée.
        Jalon echu = jalons.save(new Jalon(rt, annee, "Cahier des charges", aujourdhui.minusDays(5), admin));
        Jalon conception = jalons.save(new Jalon(rt, annee, "Conception", aujourdhui.plusDays(10), admin));
        Jalon final_ = jalons.save(new Jalon(rt, annee, "Rapport final", aujourdhui.plusDays(40), admin));

        definir(responsable, rt, List.of(ligne(echu.getId(), "Cahier des charges", -10),
                ligne(conception.getId(), "Conception", 10)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("ne peut pas être fixée dans le passé")));

        definir(responsable, rt, List.of(ligne(echu.getId(), "Cahier des charges", -5),
                ligne(conception.getId(), "Conception et maquettes", 15),
                ligne(null, "Rapport intermédiaire", 25)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jalons[*].nom", contains("Cahier des charges", "Conception et maquettes",
                        "Rapport intermédiaire")))
                .andExpect(jsonPath("$.jalons[0].passe").value(true));

        AvisJalons avis = evenements.stream(AvisJalons.class).findFirst().orElseThrow();
        assertThat(avis.premiere()).isFalse();
        assertThat(avis.supprimes()).containsExactly("Rapport final");
        assertThat(avis.calendrier()).extracting(LigneCalendrier::changement)
                .containsExactly(null, Changement.MODIFIE, Changement.NOUVEAU);
        assertThat(jalons.findById(final_.getId())).isEmpty();

        // Renvoyer la même liste ne change rien et ne prévient personne.
        long avant = evenements.stream(AvisJalons.class).count();
        List<Map<String, Object>> memes = jalons.findByFiliereIdAndAnneeIdOrderByDateLimiteAscIdAsc(rt.getId(),
                annee.getId()).stream().map(j -> ligneDate(j.getId(), j.getNom(), j.getDateLimite())).toList();
        definir(responsable, rt, memes).andExpect(status().isOk());
        assertThat(evenements.stream(AvisJalons.class).count()).isEqualTo(avant);

        // Une liste vide retire tous les jalons.
        definir(responsable, rt, List.of()).andExpect(status().isOk()).andExpect(jsonPath("$.jalons", empty()));
    }

    @Test
    void etudiantsEtEncadrantsSuiventLesJalonsDeLeursProjets() throws Exception {
        definir(responsable, rt, quatreJalons()).andExpect(status().isOk());
        jalons.save(new Jalon(gl, annee, "Soutenance blanche", aujourdhui.plusDays(50), admin));
        // Un projet créé après la définition des jalons les suit aussi.
        projet(ali, hawa, "Supervision d'un réseau");
        Utilisateur zara = profils.findAll().stream().map(ProfilEtudiant::getUtilisateur)
                .filter(u -> u.getEmail().equals("gl-001@insta.example")).findFirst().orElseThrow();
        projet(zara, hawa, "Application de gestion de stock");

        mockMvc.perform(get("/api/jalons/mes-jalons").with(role("ETUDIANT", ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].jalons[*].nom", contains("Cahier des charges", "Conception",
                        "Rapport intermédiaire", "Rapport final")))
                .andExpect(jsonPath("$.filieres[0].projets[0].titre").value("Supervision d'un réseau"))
                .andExpect(jsonPath("$.filieres[0].projets[0].etudiants").value("Ali Haggar"));
        mockMvc.perform(get("/api/jalons/mes-jalons").with(role("ETUDIANT", fatime)))
                .andExpect(jsonPath("$.filieres[0].jalons.length()").value(4))
                .andExpect(jsonPath("$.filieres[0].projets", empty()));
        mockMvc.perform(get("/api/jalons/mes-jalons").with(role("ENSEIGNANT", hawa)))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL", "RT")))
                .andExpect(jsonPath("$.filieres[0].jalons[*].nom", contains("Soutenance blanche")))
                .andExpect(jsonPath("$.filieres[1].projets[*].titre", contains("Supervision d'un réseau")));
        mockMvc.perform(get("/api/jalons/mes-jalons").with(role("RESPONSABLE", responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres", empty()));
        mockMvc.perform(get("/api/jalons/mes-jalons").with(role("ADMINISTRATEUR", admin)))
                .andExpect(status().isForbidden());
    }

    private List<Map<String, Object>> quatreJalons() {
        return List.of(ligne(null, "Cahier des charges", 10), ligne(null, "Conception", 20),
                ligne(null, "Rapport intermédiaire", 30), ligne(null, "Rapport final", 40));
    }

    private Map<String, Object> ligne(Long id, String nom, int dansJours) {
        return ligneDate(id, nom, aujourdhui.plusDays(dansJours));
    }

    private static Map<String, Object> ligneDate(Long id, String nom, LocalDate date) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("nom", nom);
        m.put("dateLimite", date.toString());
        return m;
    }

    private ResultActions definir(Utilisateur u, Filiere f, List<Map<String, Object>> lignes) throws Exception {
        String corps = lignes.stream().map(JalonTest::json).collect(Collectors.joining(",", "{\"jalons\":[", "]}"));
        return mockMvc.perform(put("/api/jalons/" + f.getId()).with(role(u.getRole().name(), u))
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static String json(Map<String, Object> m) {
        return "{\"id\":" + m.get("id") + ",\"nom\":\"" + m.get("nom") + "\",\"dateLimite\":\"" + m.get("dateLimite")
                + "\"}";
    }

    private void projet(Utilisateur etudiant, Utilisateur encadrant, String titre) {
        ProfilEtudiant profil = profils.findById(etudiant.getId()).orElseThrow();
        Groupe g = groupes.save(new Groupe(annee, profil.getFiliere(), etudiant));
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 1, List.of(profil.getFiliere()), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        projets.save(new Projet(g, sujets.save(s)));
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule, Filiere filiere) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, filiere));
        return u;
    }

    private static RequestPostProcessor role(String role, Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
