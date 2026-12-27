package td.insta.pfe.affectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;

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

import td.insta.pfe.affectation.EvenementsAffectation.Avis;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEncadrant;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEtudiant;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.InvitationRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.MoyenneEtudiantRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.Format;
import td.insta.pfe.livrable.Livrable;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.CalendrierVoeux;
import td.insta.pfe.voeu.CalendrierVoeuxRepository;

/**
 * US-24 : le responsable ajuste l'affectation groupe par groupe, avec tout sujet libre de la
 * filière et de la bonne taille, puis la publie : les projets sont créés et chacun est prévenu.
 * Publiée, elle ne se relance plus et les vœux ne se rouvrent plus ; un ajustement s'applique
 * aussitôt au projet et prévient les intéressés.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class PublicationTest {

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
    private GroupeRepository groupes;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private JalonRepository jalons;

    @Autowired
    private LivrableRepository livrables;

    @Autowired
    private ApplicationEvents evenements;

    @Autowired
    private EntityManager em;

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
        hawa = enseignant("Ahmat", "Hawa", 1);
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
    void leResponsableAjusteLAffectationPuisLaPublie() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Utilisateur fatime = etudiant("Haroun", "Fatimé", "GL-002", gl);
        Long stock = sujet(hawa, "Gestion de stock", 1, gl);
        Long biblio = sujet(hawa, "Bibliothèque numérique", 1, gl);
        Long paie = sujet(nour, "Logiciel de paie", 1, gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 2, gl);
        Long supervision = sujet(moussa, "Supervision réseau", 1, rt);
        ouvrir(gl);
        voeux(ali, stock);
        voeux(fatime, stock, biblio);
        moyenne(ali, "16");
        moyenne(fatime, "14");
        clore(gl);
        lancer(gl).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[1].sujet", nullValue()))
                .andExpect(jsonPath("$.sujetsLibres[*].titre",
                        containsInAnyOrder("Bibliothèque numérique", "Logiciel de paie",
                                "Plateforme de covoiturage")))
                .andExpect(jsonPath("$.sujetsLibres[?(@.titre == 'Bibliothèque numérique')].placesRestantes")
                        .value(0));

        ajuster(fatime, supervision, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Ce sujet n'est pas un sujet validé de GL pour cette année."));
        ajuster(fatime, covoit, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("« Plateforme de covoiturage » est prévu pour un binôme : il ne convient pas à un étudiant "
                        + "seul."));
        ajuster(fatime, stock, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("« Gestion de stock » est déjà attribué à un autre groupe."));
        ajuster(fatime, biblio, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Hawa Ahmat encadre déjà 1 projet pour une capacité de 1 : confirmez pour dépasser sa "
                        + "capacité."));
        ajuster(fatime, biblio, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[1].sujet.titre").value("Bibliothèque numérique"))
                .andExpect(jsonPath("$.lignes[1].rangVoeu").value(2))
                .andExpect(jsonPath("$.lignes[1].manuel").value(true))
                .andExpect(jsonPath("$.lignes[1].depassement").value(true));
        // Hors de ses vœux : Ali prend le sujet d'entreprise, Hawa retrouve sa capacité.
        ajuster(ali, paie, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[0].sujet.titre").value("Logiciel de paie"))
                .andExpect(jsonPath("$.lignes[0].rangVoeu", nullValue()))
                .andExpect(jsonPath("$.lignes[1].depassement").value(false))
                .andExpect(jsonPath("$.sujetsLibres[*].titre", containsInAnyOrder("Gestion de stock",
                        "Plateforme de covoiturage")));
        assertThat(projets.count()).isZero();
        assertThat(avisEtudiants()).isEmpty();

        publier(gl, responsable).andExpect(status().isOk())
                .andExpect(jsonPath("$.publication.publieePar").value("Brahim Oumar"));
        assertThat(projets.findAll()).extracting(p -> p.getSujet().getTitre(), p -> p.getEncadrant().getId())
                .containsExactlyInAnyOrder(tuple("Logiciel de paie", nour.getId()),
                        tuple("Bibliothèque numérique", hawa.getId()));
        assertThat(avisEtudiants()).extracting(AvisEtudiant::email, AvisEtudiant::avis, AvisEtudiant::sujet)
                .containsExactlyInAnyOrder(tuple("gl-001@insta.example", Avis.PUBLIE, "Logiciel de paie"),
                        tuple("gl-002@insta.example", Avis.PUBLIE, "Bibliothèque numérique"));
        assertThat(avisEncadrants()).extracting(AvisEncadrant::email, a -> a.projets().getFirst().etudiants())
                .containsExactlyInAnyOrder(tuple("n.hissein@entreprise.example", "Ali Saleh"),
                        tuple("hawa.ahmat@insta.example", "Fatimé Haroun"));
        mockMvc.perform(get("/api/voeux").with(role(fatime)))
                .andExpect(jsonPath("$.sujetAffecte.titre").value("Bibliothèque numérique"));

        publier(gl, responsable).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("L'affectation de GL est déjà publiée."));
        lancer(gl).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "L'affectation de GL est publiée : elle ne se relance plus. Ajustez les groupes un par un."));
        mockMvc.perform(put("/api/calendrier-voeux/" + gl.getId()).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"dateLimite\":\"" + Fuseau.aujourdhui().plusDays(3) + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                        .value("L'affectation de GL est publiée : les vœux ne peuvent plus être rouverts."));

        // Publiée : chaque ajustement s'applique au projet et prévient étudiants et encadrants.
        ajuster(ali, null, false).andExpect(status().isOk()).andExpect(jsonPath("$.lignes[0].sujet", nullValue()));
        assertThat(projets.findAll()).extracting(p -> p.getSujet().getTitre())
                .containsExactly("Bibliothèque numérique");
        assertThat(avisEtudiants().getLast()).extracting(AvisEtudiant::avis, AvisEtudiant::sujet)
                .containsExactly(Avis.RETIRE, "Logiciel de paie");
        assertThat(avisEncadrants().getLast()).extracting(AvisEncadrant::email, AvisEncadrant::retrait)
                .containsExactly("n.hissein@entreprise.example", true);

        ajuster(ali, stock, true).andExpect(status().isOk());
        assertThat(avisEtudiants().getLast().avis()).isEqualTo(Avis.ATTRIBUE);
        ajuster(fatime, paie, false).andExpect(status().isOk());
        assertThat(avisEtudiants().getLast()).extracting(AvisEtudiant::avis, AvisEtudiant::encadrant)
                .containsExactly(Avis.CHANGE, "Nour Hissein");
        assertThat(avisEncadrants()).hasSize(6);
        Projet projet = projets.findByGroupeId(groupes.deLEtudiant(fatime.getId(), annee.getId()).orElseThrow()
                .getId()).orElseThrow();
        assertThat(projet.getEncadrant().getId()).isEqualTo(nour.getId());
        assertThat(projets.count()).isEqualTo(2);
        // Inchangé : rien à faire, personne n'est prévenu.
        ajuster(fatime, paie, false).andExpect(status().isOk());
        assertThat(avisEncadrants()).hasSize(6);

        // US-27 : un groupe qui a déposé des livrables change de sujet, mais ne perd pas le sien.
        Jalon jalon = jalons.save(new Jalon(gl, annee, "Conception", Fuseau.aujourdhui().plusDays(20), responsable));
        livrables.save(new Livrable(projet, jalon, 1, "conception.pdf", Format.PDF, 10, "cle-test", fatime));
        ajuster(fatime, null, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(
                "Ce groupe a déjà déposé des livrables : choisissez-lui un autre sujet plutôt que de lui retirer "
                        + "le sien."));
        ajuster(fatime, biblio, true).andExpect(status().isOk());
        assertThat(projets.count()).isEqualTo(2);
    }

    @Test
    void publierEnvoieUnAvisAuxGroupesSansSujetEtRegroupeLesProjetsDeLEncadrant() throws Exception {
        Utilisateur issa = etudiant("Abakar", "Issa", "GL-001", gl);
        Utilisateur zara = etudiant("Djibrine", "Zara", "GL-002", gl);
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-003", gl);
        Utilisateur fatime = etudiant("Haroun", "Fatimé", "GL-004", gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 2, gl);
        Long stock = sujet(moussa, "Gestion de stock", 1, gl);
        publier(gl, responsable).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Lancez d'abord l'affectation de GL."));
        ouvrir(gl);
        former(issa, zara);
        voeux(issa, covoit);
        voeux(ali, stock);
        voeux(fatime, stock);
        moyenne(issa, "15");
        moyenne(zara, "12");
        moyenne(ali, "16");
        moyenne(fatime, "10");
        clore(gl);
        lancer(gl).andExpect(status().isOk());

        publier(gl, responsable).andExpect(status().isOk());
        assertThat(avisEtudiants()).extracting(AvisEtudiant::email, AvisEtudiant::avis, AvisEtudiant::camarade)
                .containsExactlyInAnyOrder(tuple("gl-001@insta.example", Avis.PUBLIE, "Zara Djibrine"),
                        tuple("gl-002@insta.example", Avis.PUBLIE, "Issa Abakar"),
                        tuple("gl-003@insta.example", Avis.PUBLIE, null),
                        tuple("gl-004@insta.example", Avis.SANS_SUJET, null));
        assertThat(avisEncadrants()).singleElement().satisfies(a -> {
            assertThat(a.email()).isEqualTo("moussa.idriss@insta.example");
            assertThat(a.projets()).extracting(p -> p.titre() + " : " + p.etudiants()).containsExactlyInAnyOrder(
                    "Plateforme de covoiturage : Issa Abakar et Zara Djibrine", "Gestion de stock : Ali Saleh");
        });
        mockMvc.perform(get("/api/voeux").with(role(fatime))).andExpect(jsonPath("$.sujetAffecte", nullValue()));
    }

    @Test
    void seulLeResponsableDeLaFiliereAjusteEtPublie() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Abdel", "a.abakar@insta.example", "x",
                Role.RESPONSABLE));
        filieres.save(new Filiere("ER", "Énergies renouvelables", Niveau.LICENCE, gi, autre));
        Long stock = sujet(hawa, "Gestion de stock", 1, gl);
        ouvrir(gl);
        voeux(ali, stock);
        moyenne(ali, "12");
        clore(gl);
        lancer(gl).andExpect(status().isOk());
        Long groupe = groupes.deLEtudiant(ali.getId(), annee.getId()).orElseThrow().getId();

        publier(gl, autre).andExpect(status().isNotFound());
        publier(gl, ali).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/affectations/" + gl.getId() + "/groupes/" + groupe).with(role(autre))
                .contentType(MediaType.APPLICATION_JSON).content("{\"sujetId\":null}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/affectations/" + gl.getId() + "/groupes/0").with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content("{\"sujetId\":null}"))
                .andExpect(status().isNotFound());
        publier(gl, admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.publication.publieePar").value("Admin Insta"));
    }

    /**
     * US-45 : tant que le planning des soutenances est un brouillon, le sujet d'un groupe se change
     * comme avant ; la publication signalera l'encadrant changé.
     */
    @Test
    void unPlanningBrouillonNeChangeRienAuxAjustements() throws Exception {
        Utilisateur fatime = etudiant("Haroun", "Fatimé", "GL-002", gl);
        Long biblio = sujet(hawa, "Bibliothèque numérique", 1, gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 1, gl);
        ouvrir(gl);
        voeux(fatime, biblio);
        moyenne(fatime, "14");
        clore(gl);
        lancer(gl).andExpect(status().isOk());
        publier(gl, responsable).andExpect(status().isOk());
        PlanningsEssai.uneSoutenance(em, gl, annee, projetDe(fatime), responsable, false);

        ajuster(fatime, covoit, false).andExpect(status().isOk());
        assertThat(projetDe(fatime).getEncadrant().getId()).isEqualTo(moussa.getId());
    }

    /**
     * US-45 : la soutenance du groupe est publiée ; son sujet ne se change plus et ne se retire plus,
     * car l'encadrant du sujet siège dans le jury (H-26).
     */
    @Test
    void uneSoutenancePublieeFigeLeSujetDuGroupe() throws Exception {
        Utilisateur fatime = etudiant("Haroun", "Fatimé", "GL-002", gl);
        Long biblio = sujet(hawa, "Bibliothèque numérique", 1, gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 1, gl);
        ouvrir(gl);
        voeux(fatime, biblio);
        moyenne(fatime, "14");
        clore(gl);
        lancer(gl).andExpect(status().isOk());
        publier(gl, responsable).andExpect(status().isOk());
        PlanningsEssai.uneSoutenance(em, gl, annee, projetDe(fatime), responsable, true);
        String refus = "La soutenance de ce groupe est publiée dans le planning de GL : son sujet ne peut plus être "
                + "changé ni retiré, car l'encadrant du sujet siège dans son jury.";

        ajuster(fatime, covoit, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(refus));
        ajuster(fatime, null, false).andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(refus));
        em.clear();
        assertThat(projetDe(fatime).getSujet().getId()).isEqualTo(biblio);
    }

    // ---------- Outils ----------

    private Projet projetDe(Utilisateur etudiant) {
        return projets.findByGroupeId(groupes.deLEtudiant(etudiant.getId(), annee.getId()).orElseThrow().getId())
                .orElseThrow();
    }


    private ResultActions ajuster(Utilisateur membre, Long sujetId, boolean forcer) throws Exception {
        Long groupe = groupes.deLEtudiant(membre.getId(), annee.getId()).orElseThrow().getId();
        return mockMvc.perform(put("/api/affectations/" + gl.getId() + "/groupes/" + groupe).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sujetId\":" + sujetId + ",\"forcer\":" + forcer + "}"));
    }

    private ResultActions publier(Filiere f, Utilisateur qui) throws Exception {
        return mockMvc.perform(post("/api/affectations/" + f.getId() + "/publication").with(role(qui)));
    }

    private List<AvisEtudiant> avisEtudiants() {
        return evenements.stream(AvisEtudiant.class).toList();
    }

    private List<AvisEncadrant> avisEncadrants() {
        return evenements.stream(AvisEncadrant.class).toList();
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
