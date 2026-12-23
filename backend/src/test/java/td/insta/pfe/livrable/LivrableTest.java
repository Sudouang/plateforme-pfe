package td.insta.pfe.livrable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
import td.insta.pfe.livrable.LivrableDtos.LivrableDepose;
import td.insta.pfe.livrable.LivrableDtos.LivrableRelu;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.stockage.StockageMemoire;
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
 * US-27 : un membre du groupe dépose un livrable (PDF ou ZIP, 20 Mo au plus) pour un jalon de sa
 * filière. Chaque dépôt crée une version ; après la date limite, il compte en retard. L'encadrant
 * et le camarade de binôme sont prévenus ; le fichier se télécharge par ceux qui suivent le projet.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class LivrableTest {

    private static final byte[] PDF = "%PDF-1.7\nun rapport fictif".getBytes(StandardCharsets.UTF_8);
    private static final byte[] ZIP = {'P', 'K', 3, 4, 20, 0, 0, 0};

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
    private StockageMemoire stockage;

    @Autowired
    private ApplicationEvents evenements;

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Utilisateur fatime;
    private Utilisateur moussa;
    private Filiere rt;
    private Filiere gl;
    private AnneeUniversitaire annee;
    private Jalon conception;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        gl = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        ali = etudiant("Haggar", "Ali", "RT-001", rt);
        fatime = etudiant("Ahmat", "Fatimé", "RT-002", rt);
        moussa = etudiant("Youssouf", "Moussa", "RT-003", rt);
        LocalDate debut = aujourdhui.minusDays(60);
        LocalDate fin = LocalDate.of(debut.getYear() + 1, 12, 31).isBefore(aujourdhui.plusDays(200))
                ? LocalDate.of(debut.getYear() + 1, 12, 31) : aujourdhui.plusDays(200);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut, fin));
        annee = annees.findByActiveTrue().orElseThrow();
        Groupe binome = groupes.save(GroupesEssai.binome(annee, rt, ali, fatime));
        projets.save(new Projet(binome, sujet("Supervision d'un réseau")));
        conception = jalons.save(new Jalon(rt, annee, "Conception", aujourdhui.plusDays(10), responsable));
    }

    @Test
    void chaqueDepotCreeUneVersionEtPrevientEncadrantEtBinome() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.format").value("PDF"))
                .andExpect(jsonPath("$.taille").value(PDF.length))
                .andExpect(jsonPath("$.deposePar").value("Ali Haggar"))
                .andExpect(jsonPath("$.enRetard").value(false));
        assertThat(evenements.stream(LivrableDepose.class))
                .extracting(LivrableDepose::email, LivrableDepose::encadrant, LivrableDepose::version)
                .containsExactlyInAnyOrder(tuple("h.ahmat@insta.example", true, 1),
                        tuple("rt-002@insta.example", false, 1));

        deposer(fatime, conception, "C:\\Users\\fatime\\maquettes.zip", ZIP)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.nomFichier").value("maquettes.zip"))
                .andExpect(jsonPath("$.format").value("ZIP"));
        assertThat(evenements.stream(LivrableDepose.class).skip(2))
                .extracting(LivrableDepose::email, LivrableDepose::auteur)
                .containsExactlyInAnyOrder(tuple("h.ahmat@insta.example", "Fatimé Ahmat"),
                        tuple("rt-001@insta.example", "Fatimé Ahmat"));
        assertThat(livrables.findAll()).allMatch(l -> stockage.contient(l.getCleStockage()));

        // La page « Jalons » montre toutes les versions, la plus récente d'abord.
        mockMvc.perform(get("/api/jalons/mes-jalons").with(role(ali)))
                .andExpect(jsonPath("$.filieres[0].projets[0].livrables[*].version", contains(2, 1)))
                .andExpect(jsonPath("$.filieres[0].projets[0].livrables[0].jalonId").value(conception.getId()));
        mockMvc.perform(get("/api/jalons/mes-jalons").with(role(hawa)))
                .andExpect(jsonPath("$.filieres[0].projets[0].livrables[*].nomFichier",
                        contains("maquettes.zip", "conception.pdf")));
    }

    @Test
    void unJalonNEstPasseQuApresLeJourDeSonEcheance() throws Exception {
        // US-72 : la page « Jalons » signale « En retard » un jalon passé sans dépôt, d'après ce seul champ.
        Jalon hier = jalons.save(new Jalon(rt, annee, "Cahier des charges", aujourdhui.minusDays(1), responsable));
        Jalon duJour = jalons.save(new Jalon(rt, annee, "Maquettes", aujourdhui, responsable));

        mockMvc.perform(get("/api/jalons/mes-jalons").with(role(ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filieres[0].jalons[*].id",
                        contains(hier.getId().intValue(), duJour.getId().intValue(), conception.getId().intValue())))
                .andExpect(jsonPath("$.filieres[0].jalons[*].passe", contains(true, false, false)))
                .andExpect(jsonPath("$.filieres[0].projets[0].livrables").isEmpty());
    }

    @Test
    void ceuxQuiSuiventLeProjetTelechargentLeFichier() throws Exception {
        deposer(ali, conception, "conception été.pdf", PDF).andExpect(status().isOk());
        Long id = livrables.findAll().getFirst().getId();
        Utilisateur admin = utilisateurs.save(new Utilisateur("Saleh", "Idriss", "i.saleh@insta.example", "x",
                Role.ADMINISTRATEUR));
        Utilisateur autreEnseignant = utilisateurs.save(new Utilisateur("Abakar", "Adoum", "a.abakar@insta.example",
                "x", Role.ENSEIGNANT));

        for (Utilisateur u : List.of(ali, fatime, hawa, responsable, admin)) {
            mockMvc.perform(get("/api/livrables/" + id + "/fichier").with(role(u)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                    .andExpect(header().string("Content-Disposition", containsString("attachment")))
                    .andExpect(header().string("Content-Disposition", containsString("UTF-8''conception%20%C3%A9t")))
                    .andExpect(content().bytes(PDF));
        }
        for (Utilisateur u : List.of(moussa, autreEnseignant)) {
            mockMvc.perform(get("/api/livrables/" + id + "/fichier").with(role(u))).andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/api/livrables/999999/fichier").with(role(ali))).andExpect(status().isNotFound());
    }

    /** US-28 : chaque version reste téléchargeable par ceux qui suivent le projet et n'est jamais supprimée. */
    @Test
    void lesVersionsPrecedentesRestentTelechargeablesEtNeSeSupprimentPas() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk());
        deposer(fatime, conception, "conception.zip", ZIP).andExpect(status().isOk());
        Livrable premiere = livrables.findAll().stream().filter(l -> l.getVersion() == 1).findFirst().orElseThrow();

        for (Utilisateur u : List.of(ali, fatime, hawa)) {
            mockMvc.perform(get("/api/livrables/" + premiere.getId() + "/fichier").with(role(u)))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(PDF));
        }
        for (Utilisateur u : List.of(ali, hawa, responsable)) {
            mockMvc.perform(delete("/api/livrables/" + premiere.getId()).with(role(u)))
                    .andExpect(status().is4xxClientError());
            mockMvc.perform(delete("/api/livrables/" + premiere.getId() + "/fichier").with(role(u)))
                    .andExpect(status().is4xxClientError());
        }
        assertThat(livrables.count()).isEqualTo(2);
        assertThat(livrables.findAll()).allMatch(l -> stockage.contient(l.getCleStockage()));
    }

    /** US-29 : une version déposée attend la relecture ; l'encadrant la marque « à revoir » puis « validée ». */
    @Test
    void lEncadrantRelitLaDerniereVersionEtLeGroupeEstPrevenu() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.reluPar").doesNotExist());
        Long id = livrables.findAll().getFirst().getId();

        relire(hawa, id, "A_REVOIR", "  Complétez le diagramme de classes.  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("A_REVOIR"))
                .andExpect(jsonPath("$.commentaire").value("Complétez le diagramme de classes."))
                .andExpect(jsonPath("$.reluPar").value("Hawa Ahmat"))
                .andExpect(jsonPath("$.reluLe").exists());
        assertThat(evenements.stream(LivrableRelu.class))
                .extracting(LivrableRelu::email, LivrableRelu::statut, LivrableRelu::version)
                .containsExactlyInAnyOrder(tuple("rt-001@insta.example", StatutRelecture.A_REVOIR, 1),
                        tuple("rt-002@insta.example", StatutRelecture.A_REVOIR, 1));

        // Même statut, même commentaire : rien ne change, personne n'est prévenu à nouveau.
        relire(hawa, id, "A_REVOIR", "Complétez le diagramme de classes.").andExpect(status().isOk());
        assertThat(evenements.stream(LivrableRelu.class)).hasSize(2);

        // L'encadrant corrige son statut tant qu'aucune version plus récente n'existe.
        relire(hawa, id, "VALIDE", " ").andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.commentaire").doesNotExist());
        assertThat(evenements.stream(LivrableRelu.class).skip(2))
                .extracting(LivrableRelu::statut, LivrableRelu::commentaire)
                .containsOnly(tuple(StatutRelecture.VALIDE, null));

        // La page « Jalons » montre la relecture à l'étudiant comme à l'encadrant.
        for (Utilisateur u : List.of(ali, hawa)) {
            mockMvc.perform(get("/api/jalons/mes-jalons").with(role(u)))
                    .andExpect(jsonPath("$.filieres[0].projets[0].livrables[0].statut").value("VALIDE"))
                    .andExpect(jsonPath("$.filieres[0].projets[0].livrables[0].reluPar").value("Hawa Ahmat"));
        }
    }

    @Test
    void uneVersionRemplaceeNeSeRelitPlus() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk());
        Long v1 = livrables.findAll().getFirst().getId();
        relire(hawa, v1, "A_REVOIR", "Ajoutez les cas d'utilisation.").andExpect(status().isOk());
        deposer(fatime, conception, "conception-v2.pdf", PDF).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));

        relire(hawa, v1, "VALIDE", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("Une version plus récente a été déposée")));
        Livrable premiere = livrables.findById(v1).orElseThrow();
        assertThat(premiere.getStatut()).isEqualTo(StatutRelecture.A_REVOIR);
        assertThat(premiere.getCommentaire()).isEqualTo("Ajoutez les cas d'utilisation.");
    }

    @Test
    void laRelectureExigeUnStatutEtUnCommentairePourARevoir() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk());
        Long id = livrables.findAll().getFirst().getId();

        relire(hawa, id, "A_REVOIR", "   ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Expliquez dans le commentaire ce qu'il faut revoir."));
        relire(hawa, id, "EN_ATTENTE", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Choisissez « à revoir » ou « validé »."));
        mockMvc.perform(put("/api/livrables/" + id + "/relecture").with(role(hawa))
                .contentType(MediaType.APPLICATION_JSON).content("{\"commentaire\":\"Bien\"}"))
                .andExpect(status().isBadRequest());
        relire(hawa, id, "VALIDE", "x".repeat(LivrableService.COMMENTAIRE_MAX + 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le commentaire dépasse 2000 caractères."));
        relire(hawa, id, "VALIDE", "x".repeat(LivrableService.COMMENTAIRE_MAX)).andExpect(status().isOk());
    }

    @Test
    void seulLEncadrantDuProjetRelit() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk());
        Long id = livrables.findAll().getFirst().getId();
        Utilisateur autreEnseignant = utilisateurs.save(new Utilisateur("Abakar", "Adoum", "a.abakar@insta.example",
                "x", Role.ENSEIGNANT));

        relire(ali, id, "VALIDE", null).andExpect(status().isForbidden());
        relire(responsable, id, "VALIDE", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Seul l'encadrant du projet relit ses livrables."));
        relire(autreEnseignant, id, "VALIDE", null).andExpect(status().isNotFound());
        relire(hawa, 999999L, "VALIDE", null).andExpect(status().isNotFound());
        assertThat(livrables.findById(id).orElseThrow().getStatut()).isEqualTo(StatutRelecture.EN_ATTENTE);
        assertThat(evenements.stream(LivrableRelu.class)).isEmpty();
    }

    @Test
    void unLivrableDUneAnneeCloseNeSeRelitPlus() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk());
        Long id = livrables.findAll().getFirst().getId();
        LocalDate debut = annee.getDateFin().plusDays(1);
        anneeService.activer(anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1),
                debut, debut.plusYears(1).minusDays(1))).id());

        relire(hawa, id, "VALIDE", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ce livrable appartient à une année universitaire close."));
    }

    @Test
    void seulsLesPdfEtZipDeVingtMoAuPlusSontAcceptes() throws Exception {
        deposer(ali, conception, "rapport.docx", PDF).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Seuls les fichiers PDF ou ZIP sont acceptés."));
        deposer(ali, conception, "rapport.pdf", "pas un PDF".getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("ne correspond pas à son extension")));
        deposer(ali, conception, "archive.zip", PDF).andExpect(status().isBadRequest());
        deposer(ali, conception, "vide.pdf", new byte[0]).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le fichier est vide."));
        byte[] gros = new byte[(int) LivrableService.TAILLE_MAX + 1];
        System.arraycopy(PDF, 0, gros, 0, PDF.length);
        deposer(ali, conception, "gros.pdf", gros).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.detail").value("Le fichier dépasse 20 Mo."));
        assertThat(livrables.count()).isZero();
        assertThat(evenements.stream(LivrableDepose.class)).isEmpty();
    }

    @Test
    void unDepotApresLaDateLimiteEstAccepteEnRetard() throws Exception {
        Jalon echu = jalons.save(new Jalon(rt, annee, "Cahier des charges", aujourdhui.minusDays(1), responsable));
        deposer(ali, echu, "cdc.pdf", PDF).andExpect(status().isOk()).andExpect(jsonPath("$.enRetard").value(true));
        assertThat(evenements.stream(LivrableDepose.class)).allMatch(LivrableDepose::enRetard);
    }

    @Test
    void seulUnMembreDUnProjetDeposePourUnJalonDeSaFiliere() throws Exception {
        deposer(moussa, conception, "c.pdf", PDF).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("pas encore de sujet affecté")));
        groupes.save(new Groupe(annee, rt, moussa));
        deposer(moussa, conception, "c.pdf", PDF).andExpect(status().isConflict());

        Jalon ailleurs = jalons.save(new Jalon(gl, annee, "Conception", aujourdhui.plusDays(10), responsable));
        deposer(ali, ailleurs, "c.pdf", PDF).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Jalon introuvable."));
        mockMvc.perform(depot(999999L, "c.pdf", PDF).with(role(ali))).andExpect(status().isNotFound());
        mockMvc.perform(depot(conception.getId(), "c.pdf", PDF).with(role(hawa))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/livrables/jalons/" + conception.getId())
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(PDF).header("X-Nom-Fichier", "c%2.pdf")
                .with(role(ali))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le nom du fichier est mal encodé."));
    }

    @Test
    void unJalonQuiADesLivrablesNeSeSupprimePlus() throws Exception {
        deposer(ali, conception, "conception.pdf", PDF).andExpect(status().isOk());
        String vide = "{\"jalons\":[]}";
        mockMvc.perform(put("/api/jalons/" + rt.getId()).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content(vide))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le jalon « Conception » a déjà reçu des livrables : il ne "
                        + "peut plus être supprimé, mais reste modifiable."));
        String renomme = "{\"jalons\":[{\"id\":" + conception.getId() + ",\"nom\":\"Conception détaillée\","
                + "\"dateLimite\":\"" + aujourdhui.plusDays(12) + "\"}]}";
        mockMvc.perform(put("/api/jalons/" + rt.getId()).with(role(responsable))
                .contentType(MediaType.APPLICATION_JSON).content(renomme))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jalons[0].nom").value("Conception détaillée"));
    }

    @Test
    void leNomDuFichierEstNettoye() {
        assertThat(LivrableService.nomFichier("../../etc/rapport.pdf")).isEqualTo("rapport.pdf");
        assertThat(LivrableService.nomFichier("  rap\u0007port.pdf ")).isEqualTo("rapport.pdf");
        assertThat(LivrableService.nomFichier(null)).isEqualTo("livrable");
        String long_ = "a".repeat(300) + ".pdf";
        assertThat(LivrableService.nomFichier(long_)).hasSize(255).endsWith("a.pdf");
        assertThat(Format.de("x.PDF", PDF)).contains(Format.PDF);
        assertThat(Format.de("x.zip", new byte[] {'P', 'K', 5, 6})).contains(Format.ZIP);
        assertThat(Format.de("x.zip", new byte[] {'P'})).isEmpty();
    }

    private ResultActions relire(Utilisateur u, Long livrableId, String statut, String commentaire)
            throws Exception {
        String texte = commentaire == null ? "null" : "\"" + commentaire + "\"";
        return mockMvc.perform(put("/api/livrables/" + livrableId + "/relecture").with(role(u))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"statut\":\"" + statut + "\",\"commentaire\":" + texte + "}"));
    }

    private ResultActions deposer(Utilisateur u, Jalon j, String nom, byte[] contenu) throws Exception {
        return mockMvc.perform(depot(j.getId(), nom, contenu).with(role(u)));
    }

    /** Envoi brut, nom encodé comme le fait le navigateur avec encodeURIComponent. */
    private static MockHttpServletRequestBuilder depot(Long jalonId, String nom, byte[] contenu) {
        return post("/api/livrables/jalons/" + jalonId).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(contenu)
                .header("X-Nom-Fichier", URLEncoder.encode(nom, StandardCharsets.UTF_8).replace("+", "%20"));
    }

    private Sujet sujet(String titre) {
        Sujet s = new Sujet(hawa, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return sujets.save(s);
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
