package td.insta.pfe.tableau;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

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

/**
 * US-35 : l'encadrant voit, pour chaque projet qu'il suit, les jalons validés et en retard, la
 * dernière réunion et les tâches en retard, puis les dernières versions qui attendent sa relecture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TableauEncadrantTest {

    private static final String URL = "/api/tableau-de-bord/encadrant";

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
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entites;

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur fatime;
    private Utilisateur hassane;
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
        hassane = etudiant("Youssouf", "Hassane", "RT-003");
        LocalDate debut = aujourdhui.minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                aujourdhui.plusDays(200)));
        annee = annees.findByActiveTrue().orElseThrow();
    }

    @Test
    void projetsSuivisAvancementReunionsEtVersionsARelire() throws Exception {
        Projet supervision = projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, rt, ali, fatime)),
                sujet(hawa, "Supervision d'un réseau", 2)));
        Projet annuaire = projets.save(new Projet(groupes.save(new Groupe(annee, rt, hassane)),
                sujet(hawa, "Annuaire du campus", 1)));
        Utilisateur moussa = utilisateurs.save(new Utilisateur("Mahamat", "Moussa", "m.mahamat@insta.example", "x",
                Role.ENSEIGNANT));
        Utilisateur saleh = etudiant("Hassan", "Saleh", "RT-004");
        Projet autre = projets.save(new Projet(groupes.save(new Groupe(annee, rt, saleh)),
                sujet(moussa, "Gestion de la bibliothèque", 1)));
        Jalon cahier = jalon("Cahier des charges", -10);
        Jalon conception = jalon("Conception", -2);
        Jalon maquettes = jalon("Maquettes", -1);
        Jalon rapport = jalon("Rapport intermédiaire", 5);
        jalon("Rapport final", 30);
        // Supervision : cahier validé en v2, rien pour la conception, maquettes en attente, rapport à revoir.
        depot(supervision, cahier, 1, StatutRelecture.A_REVOIR, ali);
        depot(supervision, cahier, 2, StatutRelecture.VALIDE, ali);
        Livrable maquettesV1 = depot(supervision, maquettes, 1, StatutRelecture.EN_ATTENTE, fatime);
        depot(supervision, rapport, 1, StatutRelecture.A_REVOIR, ali);
        // Annuaire : trois jalons validés, le rapport attend sa relecture en v2 (la v1 aussi, mais elle est remplacée).
        depot(annuaire, cahier, 1, StatutRelecture.VALIDE, hassane);
        depot(annuaire, conception, 1, StatutRelecture.VALIDE, hassane);
        depot(annuaire, maquettes, 1, StatutRelecture.VALIDE, hassane);
        Livrable rapportV1 = depot(annuaire, rapport, 1, StatutRelecture.EN_ATTENTE, hassane);
        Livrable rapportV2 = depot(annuaire, rapport, 2, StatutRelecture.EN_ATTENTE, hassane);
        // Le projet d'un autre encadrant n'apparaît pas.
        depot(autre, cahier, 1, StatutRelecture.EN_ATTENTE, saleh);
        Reunion ancienne = new Reunion(supervision, aujourdhui.minusDays(20), "Lancement du projet.", hawa);
        ancienne.ajouter("Lire la documentation", aujourdhui.minusDays(5));
        reunions.save(ancienne);
        Reunion derniere = new Reunion(supervision, aujourdhui.minusDays(3), "Revue du cahier des charges.", hawa);
        derniere.ajouter("Corriger le périmètre", aujourdhui.plusDays(2));
        derniere.ajouter("Préparer les maquettes", aujourdhui.minusDays(2)).marquer(true, ali);
        derniere.ajouter("Installer le banc de test", aujourdhui.minusDays(1));
        reunions.save(derniere);
        livrables.flush();
        deposeIlYA(maquettesV1, 3);
        deposeIlYA(rapportV1, 2);
        deposeIlYA(rapportV2, 1);
        entites.clear();

        mockMvc.perform(get(URL).with(role(hawa)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                // Le projet en retard d'abord, bien que « Annuaire » vienne avant dans l'ordre alphabétique.
                .andExpect(jsonPath("$.projets[*].titre", contains("Supervision d'un réseau", "Annuaire du campus")))
                .andExpect(jsonPath("$.projets[0].filiere").value("RT"))
                .andExpect(jsonPath("$.projets[0].etudiants").value("Ali Haggar et Fatimé Ahmat"))
                .andExpect(jsonPath("$.projets[0].valides").value(1))
                .andExpect(jsonPath("$.projets[0].jalons").value(5))
                .andExpect(jsonPath("$.projets[0].retards", contains("Conception", "Maquettes")))
                .andExpect(jsonPath("$.projets[0].derniereReunion").value(aujourdhui.minusDays(3).toString()))
                .andExpect(jsonPath("$.projets[0].tachesEnRetard").value(2))
                .andExpect(jsonPath("$.projets[0].aRelire").value(1))
                .andExpect(jsonPath("$.projets[1].etudiants").value("Hassane Youssouf"))
                .andExpect(jsonPath("$.projets[1].valides").value(3))
                .andExpect(jsonPath("$.projets[1].retards", hasSize(0)))
                .andExpect(jsonPath("$.projets[1].derniereReunion").value(nullValue()))
                .andExpect(jsonPath("$.projets[1].tachesEnRetard").value(0))
                .andExpect(jsonPath("$.projets[1].aRelire").value(1))
                // Seules les dernières versions en attente, la plus ancienne d'abord.
                .andExpect(jsonPath("$.aRelire[*].livrableId", contains(maquettesV1.getId().intValue(),
                        rapportV2.getId().intValue())))
                .andExpect(jsonPath("$.aRelire[*].jalon", contains("Maquettes", "Rapport intermédiaire")))
                .andExpect(jsonPath("$.aRelire[*].version", contains(1, 2)))
                .andExpect(jsonPath("$.aRelire[*].jours", contains(3, 1)))
                .andExpect(jsonPath("$.aRelire[*].enRetard", contains(false, false)))
                .andExpect(jsonPath("$.aRelire[0].projetId").value(supervision.getId()))
                .andExpect(jsonPath("$.aRelire[0].projet").value("Supervision d'un réseau"))
                .andExpect(jsonPath("$.aRelire[0].etudiants").value("Ali Haggar et Fatimé Ahmat"));
    }

    @Test
    void sansProjetLeTableauEstVide() throws Exception {
        Utilisateur externe = utilisateurs.save(new Utilisateur("Abakar", "Idriss", "i.abakar@exemple.td", "x",
                Role.ENCADRANT_EXTERNE));
        mockMvc.perform(get(URL).with(role(externe)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projets", hasSize(0)))
                .andExpect(jsonPath("$.aRelire", hasSize(0)));
        mockMvc.perform(get(URL).with(role(responsable))).andExpect(status().isOk());
    }

    @Test
    void reserveAuxEncadrants() throws Exception {
        mockMvc.perform(get(URL).with(role(ali))).andExpect(status().isForbidden());
        Utilisateur admin = utilisateurs.save(new Utilisateur("Admin", "Super", "admin@insta.example", "x",
                Role.ADMINISTRATEUR));
        mockMvc.perform(get(URL).with(role(admin))).andExpect(status().isForbidden());
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    private void deposeIlYA(Livrable l, int jours) {
        jdbc.update("update livrable set depose_le = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(jours * 86_400L)), l.getId());
    }

    private Livrable depot(Projet p, Jalon j, int version, StatutRelecture statut, Utilisateur auteur) {
        Livrable l = new Livrable(p, j, version, "livrable-v" + version + ".pdf", Format.PDF, 1024,
                "livrables/" + UUID.randomUUID(), auteur);
        if (statut != StatutRelecture.EN_ATTENTE) {
            l.relire(statut, statut == StatutRelecture.A_REVOIR ? "Préciser le périmètre." : null,
                    p.getEncadrant());
        }
        return livrables.save(l);
    }

    private Jalon jalon(String nom, int dansJours) {
        return jalons.save(new Jalon(rt, annee, nom, aujourdhui.plusDays(dansJours), responsable));
    }

    private Sujet sujet(Utilisateur auteur, String titre, int etudiants) {
        Sujet s = new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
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
