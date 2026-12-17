package td.insta.pfe.avancement;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
 * US-31 : le responsable de filière (ou l'administrateur) voit, pour chaque jalon, la part des
 * projets dont le livrable est validé, et les projets en retard : date limite passée sans
 * dernière version validée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AvancementTest {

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

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur hawa;
    private Filiere rt;
    private Filiere gl;
    private AnneeUniversitaire annee;
    private Jalon cahier;
    private Jalon conception;
    private Projet supervision;
    private Projet annuaire;
    private Projet messagerie;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        Utilisateur ali = etudiant("Haggar", "Ali", "RT-001");
        Utilisateur fatime = etudiant("Ahmat", "Fatimé", "RT-002");
        Utilisateur moussa = etudiant("Youssouf", "Moussa", "RT-003");
        Utilisateur khadija = etudiant("Mahamat", "Khadija", "RT-004");
        LocalDate debut = aujourdhui.minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                aujourdhui.plusDays(200)));
        annee = annees.findByActiveTrue().orElseThrow();
        supervision = projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, rt, ali, fatime)),
                sujet("Supervision d'un réseau")));
        annuaire = projets.save(new Projet(groupes.save(new Groupe(annee, rt, moussa)), sujet("Annuaire du campus")));
        messagerie = projets.save(new Projet(groupes.save(new Groupe(annee, rt, khadija)),
                sujet("Messagerie interne")));
        cahier = jalons.save(new Jalon(rt, annee, "Cahier des charges", aujourdhui.minusDays(10), responsable));
        conception = jalons.save(new Jalon(rt, annee, "Conception", aujourdhui, responsable));
        jalons.save(new Jalon(rt, annee, "Rapport final", aujourdhui.plusDays(20), responsable));
        jalons.save(new Jalon(gl, annee, "Cahier des charges", aujourdhui.plusDays(5), responsable));
    }

    @Test
    void pourcentageParJalonEtRetardsEnTete() throws Exception {
        // Supervision : v1 à revoir puis v2 validée, déposée après la date limite.
        depot(supervision, cahier, 1, StatutRelecture.A_REVOIR);
        depot(supervision, cahier, 2, StatutRelecture.VALIDE);
        // Annuaire : v1 validée, mais une v2 attend sa relecture : seule la dernière compte.
        depot(annuaire, cahier, 1, StatutRelecture.VALIDE);
        depot(annuaire, cahier, 2, StatutRelecture.EN_ATTENTE);
        // Messagerie : rien de déposé. Conception tombe aujourd'hui : personne n'est encore en retard.
        depot(supervision, conception, 1, StatutRelecture.EN_ATTENTE);

        String f = "$.filieres[0]";
        mockMvc.perform(get("/api/avancement").with(role(responsable)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annee").value(annee.getLibelle()))
                .andExpect(jsonPath("$.filieres[*].code", contains("RT")))
                .andExpect(jsonPath(f + ".projetsEnRetard").value(2))
                .andExpect(jsonPath(f + ".jalons[*].nom", contains("Cahier des charges", "Conception",
                        "Rapport final")))
                .andExpect(jsonPath(f + ".jalons[*].passe", contains(true, false, false)))
                .andExpect(jsonPath(f + ".jalons[*].projets", contains(3, 3, 3)))
                .andExpect(jsonPath(f + ".jalons[*].valides", contains(1, 0, 0)))
                .andExpect(jsonPath(f + ".jalons[*].deposes", contains(2, 1, 0)))
                .andExpect(jsonPath(f + ".jalons[*].pourcentage", contains(33, 0, 0)))
                .andExpect(jsonPath(f + ".jalons[*].enRetard", contains(2, 0, 0)))
                // Les projets en retard d'abord, puis par titre.
                .andExpect(jsonPath(f + ".projets[*].titre", contains("Annuaire du campus", "Messagerie interne",
                        "Supervision d'un réseau")))
                .andExpect(jsonPath(f + ".projets[*].retards", contains(1, 1, 0)))
                .andExpect(jsonPath(f + ".projets[0].etudiants").value("Moussa Youssouf"))
                .andExpect(jsonPath(f + ".projets[2].etudiants").value("Ali Haggar et Fatimé Ahmat"))
                .andExpect(jsonPath(f + ".projets[2].encadrant").value("Hawa Ahmat"))
                .andExpect(jsonPath(f + ".projets[0].jalons[0].etat").value("EN_ATTENTE"))
                .andExpect(jsonPath(f + ".projets[0].jalons[0].version").value(2))
                .andExpect(jsonPath(f + ".projets[0].jalons[0].enRetard").value(true))
                .andExpect(jsonPath(f + ".projets[1].jalons[0].etat").value("AUCUN"))
                .andExpect(jsonPath(f + ".projets[1].jalons[0].enRetard").value(true))
                .andExpect(jsonPath(f + ".projets[2].jalons[*].etat", contains("VALIDE", "EN_ATTENTE", "AUCUN")))
                .andExpect(jsonPath(f + ".projets[2].jalons[*].enRetard", contains(false, false, false)))
                .andExpect(jsonPath(f + ".projets[2].jalons[*].deposeEnRetard", contains(true, false, false)));
    }

    @Test
    void leResponsableVoitSesFilieresEtLAdministrateurToutes() throws Exception {
        Utilisateur admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));
        mockMvc.perform(get("/api/avancement").with(role(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[*].code", hasItems("GL", "RT")))
                // Une filière sans projet n'a pas de pourcentage.
                .andExpect(jsonPath("$.filieres[?(@.code == 'GL')].jalons[0].pourcentage", contains((Object) null)))
                .andExpect(jsonPath("$.filieres[?(@.code == 'GL')].projetsEnRetard", contains(0)));
        mockMvc.perform(get("/api/avancement").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[*].code", not(hasItem("GL"))));

        Utilisateur sansFiliere = utilisateurs.save(new Utilisateur("Abakar", "Adoum", "a.abakar@insta.example",
                "x", Role.RESPONSABLE));
        mockMvc.perform(get("/api/avancement").with(role(sansFiliere)))
                .andExpect(status().isConflict());
        for (Utilisateur u : List.of(hawa, utilisateurs.findByEmail("rt-001@insta.example").orElseThrow())) {
            mockMvc.perform(get("/api/avancement").with(role(u))).andExpect(status().isForbidden());
        }
    }

    private void depot(Projet p, Jalon j, int version, StatutRelecture statut) {
        Utilisateur auteur = p.getGroupe().getMembres().getFirst().getEtudiant();
        Livrable l = new Livrable(p, j, version, "livrable-v" + version + ".pdf", Format.PDF, 1024,
                "livrables/" + UUID.randomUUID(), auteur);
        if (statut != StatutRelecture.EN_ATTENTE) {
            l.relire(statut, statut == StatutRelecture.A_REVOIR ? "Préciser le périmètre." : null, hawa);
        }
        livrables.save(l);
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
