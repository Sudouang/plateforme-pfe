package td.insta.pfe.tableau;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.Format;
import td.insta.pfe.livrable.Livrable;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.livrable.StatutRelecture;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reunion.Reunion;
import td.insta.pfe.reunion.ReunionRepository;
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
 * US-34 : avant l'affectation, l'étudiant voit où il en est de son binôme et de ses vœux ; ensuite,
 * son sujet, le prochain jalon et l'état de son livrable, ses retards, les trois dernières
 * relectures et la dernière réunion avec ses tâches à faire.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TableauEtudiantTest {

    private static final String URL = "/api/tableau-de-bord/etudiant";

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
    private LivrableRepository livrables;

    @Autowired
    private ReunionRepository reunions;

    @Autowired
    private CalendrierVoeuxRepository calendriers;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entites;

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur fatime;
    private Filiere rt;
    private AnneeUniversitaire annee;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        ali = etudiant("Haggar", "Ali", "RT-001");
        fatime = etudiant("Ahmat", "Fatimé", "RT-002");
        LocalDate debut = aujourdhui.minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                aujourdhui.plusDays(200)));
        annee = annees.findByActiveTrue().orElseThrow();
    }

    @Test
    void avantLAffectationLesEtapesDuBinomeEtDesVoeux() throws Exception {
        Sujet supervision = sujet("Supervision d'un réseau", 1);
        Sujet annuaire = sujet("Annuaire du campus", 1);
        calendriers.save(new CalendrierVoeux(rt, annee, aujourdhui.plusDays(10), responsable));
        mockMvc.perform(post("/api/binome/invitation").with(role(ali)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"etudiantId\":" + fatime.getId() + "}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/voeux").with(role(ali)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sujets\":[" + supervision.getId() + "," + annuaire.getId() + "]}"))
                .andExpect(status().isOk());

        mockMvc.perform(get(URL).with(role(ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                .andExpect(jsonPath("$.filiere").value("RT"))
                .andExpect(jsonPath("$.projet").value(nullValue()))
                .andExpect(jsonPath("$.etapes.binomesAutorises").value(true))
                .andExpect(jsonPath("$.etapes.binomeComplet").value(false))
                .andExpect(jsonPath("$.etapes.camarade").value(nullValue()))
                .andExpect(jsonPath("$.etapes.invitationEnvoyee").value("Fatimé Ahmat"))
                .andExpect(jsonPath("$.etapes.invitationsRecues").value(0))
                .andExpect(jsonPath("$.etapes.voeux").value(2))
                .andExpect(jsonPath("$.etapes.dateLimiteVoeux").value(aujourdhui.plusDays(10).toString()))
                .andExpect(jsonPath("$.etapes.voeuxOuverts").value(true))
                .andExpect(jsonPath("$.prochaine").value(nullValue()))
                .andExpect(jsonPath("$.relectures", hasSize(0)));
        mockMvc.perform(get(URL).with(role(fatime)))
                .andExpect(jsonPath("$.etapes.invitationsRecues").value(1))
                .andExpect(jsonPath("$.etapes.voeux").value(0))
                .andExpect(jsonPath("$.etapes.dateLimiteVoeux").value(aujourdhui.plusDays(10).toString()));
    }

    @Test
    void apresLAffectationSujetEcheancesRetoursEtReunion() throws Exception {
        Projet projet = projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, rt, ali, fatime)),
                sujet("Supervision d'un réseau", 2)));
        Jalon cahier = jalon("Cahier des charges", -10);
        jalon("Conception", -2);
        Jalon maquettes = jalon("Maquettes", -1);
        Jalon rapport = jalon("Rapport intermédiaire", 5);
        jalon("Rapport final", 30);
        Livrable cdc1 = depot(projet, cahier, 1, StatutRelecture.A_REVOIR);
        Livrable cdc2 = depot(projet, cahier, 2, StatutRelecture.VALIDE);
        depot(projet, maquettes, 1, StatutRelecture.EN_ATTENTE);
        Livrable rap1 = depot(projet, rapport, 1, StatutRelecture.A_REVOIR);
        Reunion ancienne = new Reunion(projet, aujourdhui.minusDays(20), "Lancement du projet.", hawa);
        ancienne.ajouter("Lire la documentation", null);
        reunions.save(ancienne);
        Reunion derniere = new Reunion(projet, aujourdhui.minusDays(3), "Revue du cahier des charges.", hawa);
        derniere.ajouter("Corriger le périmètre", aujourdhui.plusDays(2));
        derniere.ajouter("Préparer les maquettes", null).marquer(true, ali);
        derniere.ajouter("Installer le banc de test", aujourdhui.minusDays(1));
        reunions.save(derniere);
        livrables.flush();
        Instant maintenant = Instant.now();
        reluLe(cdc1, maintenant.minus(9, ChronoUnit.DAYS));
        reluLe(cdc2, maintenant.minus(5, ChronoUnit.DAYS));
        reluLe(rap1, maintenant.minus(1, ChronoUnit.DAYS));
        entites.clear();

        mockMvc.perform(get(URL).with(role(fatime)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.etapes").value(nullValue()))
                .andExpect(jsonPath("$.projet.titre").value("Supervision d'un réseau"))
                .andExpect(jsonPath("$.projet.encadrant").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.projet.etudiants").value("Ali Haggar et Fatimé Ahmat"))
                .andExpect(jsonPath("$.projet.entreprise").value(nullValue()))
                .andExpect(jsonPath("$.prochaine.nom").value("Rapport intermédiaire"))
                .andExpect(jsonPath("$.prochaine.jours").value(5))
                .andExpect(jsonPath("$.prochaine.etat").value("A_REVOIR"))
                .andExpect(jsonPath("$.prochaine.version").value(1))
                // Passés sans version validée : « Conception » (rien déposé) et « Maquettes » (en attente).
                .andExpect(jsonPath("$.retards[*].nom", contains("Conception", "Maquettes")))
                .andExpect(jsonPath("$.retards[*].etat", contains("AUCUN", "EN_ATTENTE")))
                .andExpect(jsonPath("$.retards[*].jours", contains(-2, -1)))
                // Les relectures les plus récentes d'abord, trois au plus.
                .andExpect(jsonPath("$.relectures[*].jalon", contains("Rapport intermédiaire",
                        "Cahier des charges", "Cahier des charges")))
                .andExpect(jsonPath("$.relectures[*].version", contains(1, 2, 1)))
                .andExpect(jsonPath("$.relectures[*].statut", contains("A_REVOIR", "VALIDE", "A_REVOIR")))
                .andExpect(jsonPath("$.relectures[0].commentaire").value("Préciser le périmètre."))
                .andExpect(jsonPath("$.relectures[0].reluPar").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.reunion.date").value(aujourdhui.minusDays(3).toString()))
                .andExpect(jsonPath("$.reunion.resume").value("Revue du cahier des charges."))
                .andExpect(jsonPath("$.reunion.taches").value(3))
                .andExpect(jsonPath("$.reunion.aFaire[*].libelle", contains("Corriger le périmètre",
                        "Installer le banc de test")))
                .andExpect(jsonPath("$.reunion.aFaire[*].enRetard", contains(false, true)));
    }

    @Test
    void sansJalonNiReunionLeTableauResteVide() throws Exception {
        projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, rt, ali, fatime)),
                sujet("Annuaire du campus", 2)));
        mockMvc.perform(get(URL).with(role(ali)))
                .andExpect(jsonPath("$.projet.titre").value("Annuaire du campus"))
                .andExpect(jsonPath("$.prochaine").value(nullValue()))
                .andExpect(jsonPath("$.retards", hasSize(0)))
                .andExpect(jsonPath("$.relectures", hasSize(0)))
                .andExpect(jsonPath("$.reunion").value(nullValue()));
    }

    @Test
    void reserveAuxEtudiants() throws Exception {
        mockMvc.perform(get(URL).with(role(hawa))).andExpect(status().isForbidden());
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    private void reluLe(Livrable l, Instant quand) {
        jdbc.update("update livrable set relu_le = ? where id = ?", Timestamp.from(quand), l.getId());
    }

    private Livrable depot(Projet p, Jalon j, int version, StatutRelecture statut) {
        Livrable l = new Livrable(p, j, version, "livrable-v" + version + ".pdf", Format.PDF, 1024,
                "livrables/" + UUID.randomUUID(), ali);
        if (statut != StatutRelecture.EN_ATTENTE) {
            l.relire(statut, statut == StatutRelecture.A_REVOIR ? "Préciser le périmètre." : null, hawa);
        }
        return livrables.save(l);
    }

    private Jalon jalon(String nom, int dansJours) {
        return jalons.save(new Jalon(rt, annee, nom, aujourdhui.plusDays(dansJours), responsable));
    }

    private Sujet sujet(String titre, int etudiants) {
        Sujet s = new Sujet(hawa, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", etudiants, List.of(rt), List.of("Linux")));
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
