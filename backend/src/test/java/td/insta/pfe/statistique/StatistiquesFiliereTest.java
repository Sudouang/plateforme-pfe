package td.insta.pfe.statistique;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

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
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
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
import td.insta.pfe.voeu.ListeVoeux;
import td.insta.pfe.voeu.ListeVoeuxRepository;

/**
 * US-36 : le responsable de filière voit le taux d'affectation, l'état des sujets, l'offre et la
 * demande par domaine et la charge des encadrants de ses filières ; l'administrateur les voit toutes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StatistiquesFiliereTest {

    private static final String URL = "/api/statistiques";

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
    private ProfilEnseignantRepository profilsEnseignants;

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
    private ListeVoeuxRepository listes;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entites;

    private Utilisateur responsable;
    private Utilisateur responsableGl;
    private Utilisateur hawa;
    private Utilisateur moussa;
    private Utilisateur khalil;
    private Departement gi;
    private Filiere rt;
    private Filiere gl;
    private AnneeUniversitaire annee;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        responsableGl = utilisateurs.save(new Utilisateur("Abdel", "Zara", "z.abdel@insta.example", "x",
                Role.RESPONSABLE));
        gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, responsableGl));
        hawa = enseignant("Ahmat", "Hawa", 2);
        moussa = enseignant("Mahamat", "Moussa", 3);
        khalil = utilisateurs.save(new Utilisateur("Adoum", "Khalil", "k.adoum@exemple.td", "x",
                Role.ENCADRANT_EXTERNE));
        LocalDate aujourdhui = Fuseau.aujourdhui();
        LocalDate debut = aujourdhui.minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                aujourdhui.plusDays(200)));
        annee = annees.findByActiveTrue().orElseThrow();
    }

    @Test
    void tauxEtatDesSujetsDomainesEtCharge() throws Exception {
        Utilisateur ali = etudiant("Haggar", "Ali", "RT-001", rt);
        Utilisateur fatime = etudiant("Ahmat", "Fatimé", "RT-002", rt);
        Utilisateur hassane = etudiant("Youssouf", "Hassane", "RT-003", rt);
        Utilisateur saleh = etudiant("Hassan", "Saleh", "RT-004", rt);
        Utilisateur achta = etudiant("Ali", "Achta", "RT-005", rt);
        Sujet supervision = valide(hawa, "Supervision d'un réseau", "Réseaux", rt);
        Sujet wifi = valide(hawa, "Couverture Wi-Fi du campus", " réseaux ", rt);
        Sujet pareFeu = valide(moussa, "Pare-feu applicatif", "Sécurité", rt);
        Sujet boutique = valide(khalil, "Boutique en ligne", "Développement web", rt);
        Sujet soumis = sujet(hawa, "Détection d'intrusions", "Intelligence artificielle", rt);
        soumis.soumettre();
        sujets.save(soumis);
        Sujet refuse = sujet(moussa, "Messagerie interne", "Réseaux", rt);
        refuse.soumettre();
        refuse.refuser(responsable, "Sujet trop proche d'un autre.");
        sujets.save(refuse);
        sujets.save(sujet(hawa, "Brouillon non soumis", "Réseaux", rt));

        Groupe binome = groupes.save(GroupesEssai.binome(annee, rt, ali, fatime));
        Groupe seul = groupes.save(new Groupe(annee, rt, hassane));
        Groupe sansProjet = groupes.save(new Groupe(annee, rt, achta));
        projets.save(new Projet(binome, supervision));
        projets.save(new Projet(seul, pareFeu));
        projets.save(new Projet(groupes.save(new Groupe(annee, rt, saleh)), boutique));
        voeux(binome, ali, supervision, pareFeu);
        voeux(seul, hassane, pareFeu, wifi);
        voeux(sansProjet, achta, wifi);
        // Hawa suit aussi deux projets en GL : trois en tout pour une capacité de deux.
        projets.save(new Projet(groupes.save(new Groupe(annee, gl, etudiant("Idriss", "Mariam", "GL-001", gl))),
                valide(hawa, "Application de covoiturage", "Développement mobile", gl)));
        projets.save(new Projet(groupes.save(new Groupe(annee, gl, etudiant("Abakar", "Issa", "GL-002", gl))),
                valide(hawa, "Gestion des stages", "Développement web", gl)));
        entites.flush();
        entites.clear();

        mockMvc.perform(get(URL).with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath("$.filieres[0].affectation.etudiants").value(5))
                .andExpect(jsonPath("$.filieres[0].affectation.affectes").value(4))
                .andExpect(jsonPath("$.filieres[0].affectation.pourcentage").value(80))
                .andExpect(jsonPath("$.filieres[0].affectation.projets").value(3))
                // Le brouillon ne compte pas ; trois des quatre sujets validés sont pourvus.
                .andExpect(jsonPath("$.filieres[0].sujets.soumis").value(1))
                .andExpect(jsonPath("$.filieres[0].sujets.valides").value(4))
                .andExpect(jsonPath("$.filieres[0].sujets.refuses").value(1))
                .andExpect(jsonPath("$.filieres[0].sujets.pourvus").value(3))
                // « Réseaux » et « réseaux » ne font qu'un ; le plus demandé d'abord.
                .andExpect(jsonPath("$.filieres[0].domaines[*].nom",
                        contains("Réseaux", "Sécurité", "Développement web")))
                .andExpect(jsonPath("$.filieres[0].domaines[*].sujets", contains(2, 1, 1)))
                .andExpect(jsonPath("$.filieres[0].domaines[*].voeux", contains(3, 2, 0)))
                .andExpect(jsonPath("$.filieres[0].domaines[*].premiersVoeux", contains(2, 1, 0)))
                // Hawa dépasse sa capacité : elle vient d'abord ; l'externe n'a pas de capacité.
                .andExpect(jsonPath("$.filieres[0].charges[*].nom",
                        contains("Hawa Ahmat", "Khalil Adoum", "Moussa Mahamat")))
                .andExpect(jsonPath("$.filieres[0].charges[*].projetsFiliere", contains(1, 1, 1)))
                .andExpect(jsonPath("$.filieres[0].charges[*].projets", contains(3, 1, 1)))
                .andExpect(jsonPath("$.filieres[0].charges[*].depassement", contains(true, false, false)))
                .andExpect(jsonPath("$.filieres[0].charges[*].externe", contains(false, true, false)))
                .andExpect(jsonPath("$.filieres[0].charges[0].capacite").value(2))
                .andExpect(jsonPath("$.filieres[0].charges[1].capacite").value(nullValue()));

        mockMvc.perform(get(URL).with(role(responsableGl)))
                .andExpect(jsonPath("$.filieres[*].code", contains("GL")))
                .andExpect(jsonPath("$.filieres[0].affectation.pourcentage").value(100))
                .andExpect(jsonPath("$.filieres[0].charges[0].projetsFiliere").value(2))
                .andExpect(jsonPath("$.filieres[0].charges[0].depassement").value(true));
    }

    @Test
    void lAdministrateurVoitToutesLesFilieresMemeVides() throws Exception {
        Utilisateur admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));
        mockMvc.perform(get(URL).with(role(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[*].code", hasItems("GL", "RT")))
                // Sans étudiant, pas de pourcentage.
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].affectation.pourcentage",
                        contains((Object) null)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].domaines[*]", hasSize(0)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'RT')].charges[*]", hasSize(0)));
        Utilisateur sansFiliere = utilisateurs.save(new Utilisateur("Abakar", "Adoum", "a.abakar@insta.example",
                "x", Role.RESPONSABLE));
        mockMvc.perform(get(URL).with(role(sansFiliere))).andExpect(status().isConflict());
    }

    @Test
    void reserveAuxResponsablesEtALAdministrateur() throws Exception {
        Utilisateur ali = etudiant("Haggar", "Ali", "RT-001", rt);
        for (Utilisateur u : List.of(hawa, khalil, ali)) {
            mockMvc.perform(get(URL).with(role(u))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    private void voeux(Groupe groupe, Utilisateur auteur, Sujet... classes) {
        ListeVoeux liste = listes.saveAndFlush(new ListeVoeux(groupe, auteur));
        for (int i = 0; i < classes.length; i++) {
            jdbc.update("insert into voeu (liste_id, sujet_id, rang) values (?, ?, ?)", liste.getId(),
                    classes[i].getId(), i + 1);
        }
    }

    private Sujet valide(Utilisateur auteur, String titre, String domaine, Filiere filiere) {
        Sujet s = sujet(auteur, titre, domaine, filiere);
        s.soumettre();
        s.valider(filiere.getResponsable());
        return sujets.save(s);
    }

    private Sujet sujet(Utilisateur auteur, String titre, String domaine, Filiere filiere) {
        return new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null, domaine,
                2, List.of(filiere), List.of("Linux")));
    }

    private Utilisateur enseignant(String nom, String prenom, int capacite) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", Role.ENSEIGNANT));
        profilsEnseignants.save(new ProfilEnseignant(u, "Docteur", gi, capacite));
        return u;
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
