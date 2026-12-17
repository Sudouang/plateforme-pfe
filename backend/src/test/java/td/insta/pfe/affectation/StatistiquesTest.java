package td.insta.pfe.affectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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

import td.insta.pfe.affectation.EvenementsAffectation.Avis;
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
import td.insta.pfe.voeu.CalendrierVoeux;
import td.insta.pfe.voeu.CalendrierVoeuxRepository;

/**
 * US-25 : statistiques de l'affectation, attribution d'un sujet aux étudiants qui n'ont classé
 * aucun sujet et export CSV du résultat.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class StatistiquesTest {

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
    private ApplicationEvents evenements;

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
    void lesEtudiantsSansVoeuxRecoiventUnSujetDuResponsable() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Utilisateur issa = etudiant("Abakar", "Issa", "GL-004", gl);
        Utilisateur zara = etudiant("Djibrine", "Zara", "GL-005", gl);
        Utilisateur ousmane = etudiant("Yaya", "Ousmane", "GL-006", gl);
        Utilisateur rachid = etudiant("Adoum", "Rachid", "RT-001", rt);
        Long stock = sujet(hawa, "Gestion de stock", 1, gl);
        Long biblio = sujet(hawa, "Bibliothèque numérique", 1, gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 2, gl);
        ouvrir(gl);
        former(issa, zara);
        voeux(ali, stock);
        moyenne(ali, "16");
        moyenne(issa, "15");
        moyenne(zara, "12");
        clore(gl);
        attribuer(ousmane, biblio).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Lancez d'abord l'affectation de GL."));
        lancer(gl).andExpect(status().isOk())
                .andExpect(jsonPath("$.sansVoeux[0].etudiantId").value(issa.getId()))
                .andExpect(jsonPath("$.sansVoeux[0].membres[*].nom", contains("Issa Abakar", "Zara Djibrine")))
                .andExpect(jsonPath("$.sansVoeux[1].membres[*].nom", contains("Ousmane Yaya")))
                .andExpect(jsonPath("$.statistiques.etudiants").value(4))
                .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(1));

        attribuer(ousmane, covoit).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("« Plateforme de covoiturage » est prévu pour un binôme : il ne convient pas à un étudiant "
                        + "seul."));
        attribuer(ousmane, stock).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("« Gestion de stock » est déjà attribué à un autre groupe."));
        attribuer(rachid, biblio).andExpect(status().isNotFound());
        attribuer(ousmane, null).andExpect(status().isOk()).andExpect(jsonPath("$.lignes.length()").value(1));
        // Ousmane, seul et sans groupe, en reçoit un ; il passe après les autres, sans moyenne.
        attribuer(ousmane, biblio).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[1].ordre").value(2))
                .andExpect(jsonPath("$.lignes[1].membres[0].nom").value("Ousmane Yaya"))
                .andExpect(jsonPath("$.lignes[1].moyenne", nullValue()))
                .andExpect(jsonPath("$.lignes[1].sujet.titre").value("Bibliothèque numérique"))
                .andExpect(jsonPath("$.lignes[1].rangVoeu", nullValue()))
                .andExpect(jsonPath("$.lignes[1].sansVoeux").value(true))
                .andExpect(jsonPath("$.lignes[1].manuel").value(true))
                .andExpect(jsonPath("$.sansVoeux[*].etudiantId", contains(issa.getId().intValue())));
        assertThat(groupes.deLEtudiant(ousmane.getId(), annee.getId())).isPresent();
        // Le binôme sans vœux passe par l'un ou l'autre de ses membres.
        attribuer(zara, covoit).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[2].membres[*].nom", contains("Issa Abakar", "Zara Djibrine")))
                .andExpect(jsonPath("$.lignes[2].moyenne").value(13.5))
                .andExpect(jsonPath("$.sansVoeux", empty()))
                // Les groupes sans vœux ne comptent pas dans les rangs obtenus.
                .andExpect(jsonPath("$.statistiques.groupesAvecVoeux").value(1))
                .andExpect(jsonPath("$.statistiques.parRang", contains(1, 0, 0, 0, 0)))
                .andExpect(jsonPath("$.statistiques.tauxPremierVoeu").value(100))
                .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(4));
        mockMvc.perform(get("/api/affectations").with(role(responsable)))
                .andExpect(jsonPath("$.filieres[0].etudiantsNonAffectes").value(0));
        // Retirer son sujet laisse le groupe dans le résultat, sans sujet.
        attribuer(ousmane, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes[1].sujet", nullValue()))
                .andExpect(jsonPath("$.sansVoeux", empty()))
                .andExpect(jsonPath("$.statistiques.sansSujet").value(0))
                .andExpect(jsonPath("$.statistiques.etudiantsAffectes").value(3));

        // Publiée : l'attribution crée le projet et prévient l'étudiant.
        publier(gl, responsable).andExpect(status().isOk());
        attribuer(ousmane, biblio).andExpect(status().isOk());
        assertThat(projets.findByGroupeId(groupes.deLEtudiant(ousmane.getId(), annee.getId()).orElseThrow()
                .getId())).isPresent();
        assertThat(avisEtudiants().getLast()).extracting(AvisEtudiant::email, AvisEtudiant::avis)
                .containsExactly("gl-006@insta.example", Avis.ATTRIBUE);
    }

    @Test
    void leResultatSExporteEnCsvUneLigneParEtudiant() throws Exception {
        Utilisateur ali = etudiant("Saleh", "Ali", "GL-001", gl);
        Utilisateur fatime = etudiant("Haroun", "Fatimé", "GL-002", gl);
        Utilisateur issa = etudiant("Abakar", "Issa", "GL-004", gl);
        Utilisateur zara = etudiant("Djibrine", "Zara", "GL-005", gl);
        etudiant("Yaya", "Ousmane", "GL-006", gl);
        Long stock = sujet(hawa, "Gestion de stock", 1, gl);
        Long paie = sujet(nour, "Logiciel de paie; version 2", 1, gl);
        Long covoit = sujet(moussa, "Plateforme de covoiturage", 2, gl);
        exporter(gl, responsable).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("L'affectation de GL n'est pas encore lancée : rien à exporter."));
        ouvrir(gl);
        former(issa, zara);
        voeux(ali, stock);
        voeux(fatime, stock);
        voeux(issa, covoit);
        moyenne(ali, "16");
        moyenne(fatime, "14");
        moyenne(issa, "13");
        moyenne(zara, "13.25");
        clore(gl);
        lancer(gl).andExpect(status().isOk());
        ajuster(fatime, paie, false).andExpect(status().isOk());

        String csv = exporter(gl, responsable).andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"affectation-GL-" + annee.getLibelle() + ".csv\""))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF" + ExportAffectation.ENTETE + "\r\n");
        assertThat(csv.substring(1).split("\r\n")).containsExactly(ExportAffectation.ENTETE,
                "1;GL-001;Ali Saleh;;16,00;Gestion de stock;Hawa Ahmat;;1er sur 1;Non",
                "2;GL-002;Fatimé Haroun;;14,00;\"Logiciel de paie; version 2\";Nour Hissein;;Hors vœux;Oui",
                "3;GL-004;Issa Abakar;Zara Djibrine;13,125;Plateforme de covoiturage;Moussa Idriss;;1er sur 1;Non",
                "3;GL-005;Zara Djibrine;Issa Abakar;13,125;Plateforme de covoiturage;Moussa Idriss;;1er sur 1;Non",
                ";GL-006;Ousmane Yaya;;;;;;Sans vœux;Non");

        Utilisateur autre = utilisateurs.save(new Utilisateur("Abakar", "Abdel", "a.abakar@insta.example", "x",
                Role.RESPONSABLE));
        filieres.save(new Filiere("ER", "Énergies renouvelables", Niveau.LICENCE, gi, autre));
        exporter(gl, autre).andExpect(status().isNotFound());
        exporter(gl, ali).andExpect(status().isForbidden());
    }

    @Test
    void lesCellulesNeSontNiCoupeesNiExecuteesParLeTableur() {
        assertThat(ExportAffectation.cellule("=SOMME(A1:A3)")).isEqualTo("'=SOMME(A1:A3)");
        assertThat(ExportAffectation.cellule("-1")).isEqualTo("'-1");
        assertThat(ExportAffectation.cellule("a;b")).isEqualTo("\"a;b\"");
        assertThat(ExportAffectation.cellule("le \"meilleur\"")).isEqualTo("\"le \"\"meilleur\"\"\"");
        assertThat(ExportAffectation.cellule("deux\nlignes")).isEqualTo("\"deux\nlignes\"");
        assertThat(ExportAffectation.cellule("")).isEmpty();
        assertThat(ExportAffectation.moyenne(new BigDecimal("16.000"))).isEqualTo("16,00");
        assertThat(ExportAffectation.moyenne(new BigDecimal("13.500"))).isEqualTo("13,50");
        assertThat(ExportAffectation.moyenne(null)).isEmpty();
        assertThat(AffectationService.pourcentage(1, 3)).isEqualTo(33);
        assertThat(AffectationService.pourcentage(0, 0)).isNull();
    }

    // ---------- Outils ----------

    private ResultActions ajuster(Utilisateur membre, Long sujetId, boolean forcer) throws Exception {
        Long groupe = groupes.deLEtudiant(membre.getId(), annee.getId()).orElseThrow().getId();
        return mockMvc.perform(put("/api/affectations/" + gl.getId() + "/groupes/" + groupe).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sujetId\":" + sujetId + ",\"forcer\":" + forcer + "}"));
    }

    private ResultActions attribuer(Utilisateur etudiant, Long sujetId) throws Exception {
        return mockMvc.perform(put("/api/affectations/" + gl.getId() + "/etudiants/" + etudiant.getId())
                .with(role(responsable)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sujetId\":" + sujetId + "}"));
    }

    private ResultActions exporter(Filiere f, Utilisateur qui) throws Exception {
        return mockMvc.perform(get("/api/affectations/" + f.getId() + "/export").with(role(qui)));
    }

    private ResultActions publier(Filiere f, Utilisateur qui) throws Exception {
        return mockMvc.perform(post("/api/affectations/" + f.getId() + "/publication").with(role(qui)));
    }

    private List<AvisEtudiant> avisEtudiants() {
        return evenements.stream(AvisEtudiant.class).toList();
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
