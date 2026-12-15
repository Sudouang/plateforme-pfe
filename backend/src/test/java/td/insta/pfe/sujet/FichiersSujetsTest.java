package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.SujetService.SujetDecide;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** US-18 : le responsable de filière exporte ses sujets en Excel et en PDF, et en importe depuis Excel. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class FichiersSujetsTest {

    private static final String[] ENTETE = {"Titre", "Encadrant (e-mail)", "Domaine", "Étudiants", "Filières",
        "Technologies", "Description", "Objectifs", "Prérequis"};
    /** Colonne « Statut » de l'export : juste après les colonnes reprises à l'import. */
    private static final int STATUT = ColonneSujet.values().length;
    private static final int MOTIF = STATUT + 5;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private ApplicationEvents evenements;

    private Long auteurId;
    private Long respGlId;
    private Long respRtId;
    private Long respIaId;
    private Long gl;
    private Long rt;

    @BeforeEach
    void preparer() throws Exception {
        auteurId = personne("Ousmane", "Brahim", "o.brahim@insta.td", Role.ENSEIGNANT).getId();
        Utilisateur respGl = personne("Mahamat", "Zara", "z.mahamat@insta.td", Role.RESPONSABLE);
        Utilisateur respRt = personne("Idriss", "Ali", "a.idriss@insta.td", Role.RESPONSABLE);
        Utilisateur respIa = personne("Saleh", "Amina", "a.saleh@insta.td", Role.RESPONSABLE);
        respGlId = respGl.getId();
        respRtId = respRt.getId();
        respIaId = respIa.getId();
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        gl = filiere("GL", "Génie logiciel", gi, respGl);
        rt = filiere("RT", "Réseaux et télécommunications", gi, respRt);
        Long ia = filiere("IA", "Intelligence artificielle", gi, respIa);
        anneeService.creer(new DemandeAnnee("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));

        Long valide = proposer("Suivi des stocks", gl, rt);
        soumettre(valide);
        decider(valide, respRtId, null);
        Long refuse = proposer("Application de covoiturage", gl);
        soumettre(refuse);
        decider(refuse, respGlId, "Objectifs trop vagues.");
        soumettre(proposer("Messagerie interne", rt));
        proposer("Brouillon en cours", gl);
        Long autreFiliere = proposer("Reconnaissance d'images", ia);
        soumettre(autreFiliere);
        decider(autreFiliere, respIaId, null);
        evenements.clear();
    }

    // ---------- Export ----------

    @Test
    void lExportExcelSuitLesSujetsDeSesFilieresHorsBrouillons() throws Exception {
        byte[] octets = mockMvc.perform(get("/api/sujets/export/excel").with(responsable(respGlId)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", FichiersSujetsController.XLSX.toString()))
                .andExpect(header().string("Content-Disposition", containsString("sujets-2025-2026.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();

        List<List<String>> lignes = lire(octets);
        assertThat(lignes.get(0)).startsWith("Titre", "Encadrant (e-mail)", "Domaine", "Étudiants", "Filières",
                "Technologies (facultatif)");
        assertThat(lignes.get(0).get(STATUT)).isEqualTo("Statut");
        assertThat(lignes).hasSize(3);
        assertThat(lignes.get(1)).startsWith("Application de covoiturage", "o.brahim@insta.td", "Génie logiciel",
                "1", "GL");
        assertThat(lignes.get(1).get(STATUT)).isEqualTo("Refusé");
        assertThat(lignes.get(1).get(STATUT + 3)).isEqualTo("Zara Mahamat");
        assertThat(lignes.get(1).get(MOTIF)).isEqualTo("Objectifs trop vagues.");
        assertThat(lignes.get(2)).startsWith("Suivi des stocks", "o.brahim@insta.td");
        assertThat(lignes.get(2).get(4)).isEqualTo("GL, RT");
        assertThat(lignes.get(2).get(STATUT)).isEqualTo("Validé");
        assertThat(lignes.get(2).get(STATUT + 3)).isEqualTo("Ali Idriss");
        assertThat(lignes.get(2).get(STATUT + 2)).matches("\\d\\d/\\d\\d/\\d{4} \\d\\d:\\d\\d");

        List<List<String>> rt = lire(mockMvc.perform(get("/api/sujets/export/excel").with(responsable(respRtId)))
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(rt).extracting(l -> l.get(0)).containsExactly("Titre", "Messagerie interne", "Suivi des stocks");
        assertThat(rt.get(1).get(STATUT)).isEqualTo("En attente de validation");
    }

    @Test
    void lExportPdfEstLeCatalogueDesSeulsSujetsValides() throws Exception {
        byte[] octets = mockMvc.perform(get("/api/sujets/export/pdf").with(responsable(respGlId)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string("Content-Disposition", containsString("catalogue-sujets-2025-2026.pdf")))
                .andReturn().getResponse().getContentAsByteArray();

        String texte = texte(octets);
        assertThat(texte).contains("Catalogue des sujets de PFE", "2025-2026", "GL – Génie logiciel",
                "1. Suivi des stocks", "Brahim Ousmane", "1 sujet validé");
        assertThat(texte).doesNotContain("covoiturage", "Messagerie", "Brouillon", "Reconnaissance");
    }

    @Test
    void lePdfSansSujetValideLeDit() throws Exception {
        Utilisateur seul = personne("Abakar", "Fatimé", "f.abakar@insta.td", Role.RESPONSABLE);
        Departement ge = departements.save(new Departement("GE", "Génie électrique"));
        filiere("ER", "Énergies renouvelables", ge, seul);
        byte[] octets = mockMvc.perform(get("/api/sujets/export/pdf").with(responsable(seul.getId())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(texte(octets)).contains("Aucun sujet n'a encore été validé pour ces filières.");
    }

    @Test
    void sansFiliereOuSansAnneeActiveRienNEstExporte() throws Exception {
        Long sansFiliere = personne("Hassan", "Moussa", "m.hassan@insta.td", Role.RESPONSABLE).getId();
        mockMvc.perform(get("/api/sujets/export/excel").with(responsable(sansFiliere)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("responsable d'aucune filière active")));
        mockMvc.perform(multipart("/api/sujets/import").file(fichier(classeur(ENTETE)))
                        .with(responsable(sansFiliere)))
                .andExpect(status().isConflict());
    }

    // ---------- Modèle et import ----------

    @Test
    void leModeleRempliSImporteAvecSesColonnesFacultatives() throws Exception {
        byte[] modele = mockMvc.perform(get("/api/sujets/import/modele").with(responsable(respGlId)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("modele-import-sujets.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();

        byte[] rempli;
        try (Workbook c = WorkbookFactory.create(new ByteArrayInputStream(modele))) {
            Row exemple = c.getSheetAt(0).getRow(1);
            exemple.getCell(1).setCellValue("O.Brahim@insta.td ");
            exemple.getCell(4).setCellValue("gl");
            rempli = octets(c);
        }
        importer(rempli, false, respGlId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importe").value(true))
                .andExpect(jsonPath("$.sujets[0].technologies", contains("Angular", "Spring Boot")))
                .andExpect(jsonPath("$.sujets[0].nbEtudiants").value(2));

        Sujet importe = sujets.findAll().stream()
                .filter(s -> s.getTitre().startsWith("Application de suivi des stocks")).findFirst().orElseThrow();
        assertThat(importe.getPrerequis()).isEqualTo("Bases de Java");
    }

    @Test
    void laSimulationNeCreeRienPuisLImportValideLesSujets() throws Exception {
        long avant = sujets.count();
        byte[] fichier = classeur(ENTETE,
                ligne("Gestion des notes", "o.brahim@insta.td", "Génie logiciel", "binôme", "GL", "Java ; PostgreSQL",
                        "Une description", "Des objectifs", ""),
                ligne("", "", "", "", "", "", "", "", ""),
                ligne("Annuaire des anciens", "z.mahamat@insta.td", "Génie logiciel", "1", "GL", "", "Description",
                        "Objectifs", "Bases du web"));

        importer(fichier, true, respGlId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(2))
                .andExpect(jsonPath("$.importe").value(false))
                .andExpect(jsonPath("$.erreurs", empty()))
                .andExpect(jsonPath("$.sujets[*].ligne", contains(2, 4)))
                .andExpect(jsonPath("$.sujets[0].encadrant").value("Brahim Ousmane"))
                .andExpect(jsonPath("$.sujets[0].nbEtudiants").value(2))
                .andExpect(jsonPath("$.sujets[0].technologies", contains("Java", "PostgreSQL")))
                .andExpect(jsonPath("$.sujets[0].filieres", contains("GL")));
        assertThat(sujets.count()).isEqualTo(avant);
        assertThat(evenements.stream(SujetDecide.class)).isEmpty();

        importer(fichier, false, respGlId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importe").value(true));
        assertThat(sujets.count()).isEqualTo(avant + 2);
        Sujet notes = sujets.findAll().stream().filter(s -> s.getTitre().equals("Gestion des notes")).findFirst()
                .orElseThrow();
        assertThat(notes.getStatut()).isEqualTo(StatutSujet.VALIDE);
        assertThat(notes.getAuteur().getId()).isEqualTo(auteurId);
        assertThat(notes.getDecideur().getId()).isEqualTo(respGlId);
        assertThat(notes.getAnnee().getLibelle()).isEqualTo("2025-2026");
        assertThat(evenements.stream(SujetDecide.class)).extracting(SujetDecide::email)
                .containsExactly("o.brahim@insta.td", "z.mahamat@insta.td");

        mockMvc.perform(get("/api/sujets/catalogue").with(role("ENSEIGNANT", auteurId)))
                .andExpect(jsonPath("$.sujets[*].titre", hasItem("Gestion des notes")));
    }

    @Test
    void uneSeuleLigneFauteEmpecheToutLImport() throws Exception {
        personne("Djimet", "Paul", "p.djimet@insta.td", Role.ETUDIANT);
        long avant = sujets.count();
        byte[] fichier = classeur(ENTETE,
                ligne("Sujet correct", "o.brahim@insta.td", "Génie logiciel", "1", "GL", "", "D", "O", ""),
                ligne("Encadrant inconnu", "personne@insta.td", "Génie logiciel", "1", "GL", "", "D", "O", ""),
                ligne("Étudiant encadrant", "p.djimet@insta.td", "Génie logiciel", "1", "GL", "", "D", "O", ""),
                ligne("Filière d'autrui", "o.brahim@insta.td", "Génie logiciel", "1", "GL, IA", "", "D", "O", ""),
                ligne("Trois étudiants", "o.brahim@insta.td", "Génie logiciel", "trois", "GL", "", "D", "O", ""),
                ligne("suivi des STOCKS", "o.brahim@insta.td", "Génie logiciel", "1", "GL", "", "D", "O", ""),
                ligne("Sujet correct", "o.brahim@insta.td", "Génie logiciel", "2", "GL", "", "D", "O", ""),
                ligne("", "o.brahim@insta.td", "", "", "", "", "", "", ""),
                ligne("T".repeat(201), "o.brahim@insta.td", "Génie logiciel", "1", "GL",
                        "A, B, C, D, E, F, G, H, I, J, K", "D", "O", ""));

        importer(fichier, false, respGlId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importe").value(false))
                .andExpect(jsonPath("$.sujets", hasSize(1)))
                .andExpect(jsonPath("$.erreurs[*].ligne", contains(3, 4, 5, 6, 7, 8, 9, 10)))
                .andExpect(jsonPath("$.erreurs[0].messages[0]")
                        .value("Aucun enseignant actif n'a l'adresse personne@insta.td."))
                .andExpect(jsonPath("$.erreurs[1].messages[0]")
                        .value("Aucun enseignant actif n'a l'adresse p.djimet@insta.td."))
                .andExpect(jsonPath("$.erreurs[2].messages[0]").value(
                        "Vous n'êtes pas responsable de la filière « IA » : seules GL sont acceptées."))
                .andExpect(jsonPath("$.erreurs[3].messages[0]")
                        .value("Nombre d'étudiants invalide : « trois » (1 ou 2)."))
                .andExpect(jsonPath("$.erreurs[4].messages[0]")
                        .value("Ce sujet existe déjà pour Brahim Ousmane cette année."))
                .andExpect(jsonPath("$.erreurs[5].messages[0]")
                        .value("Même sujet et même encadrant qu'à la ligne 2."))
                .andExpect(jsonPath("$.erreurs[6].identite").value("Sans titre"))
                .andExpect(jsonPath("$.erreurs[6].messages", contains("Le titre manque.", "La description manque.",
                        "Les objectifs manquent.", "Le domaine manque.", "Nombre d'étudiants manquant.",
                        "Aucune filière indiquée.")))
                .andExpect(jsonPath("$.erreurs[7].messages", contains("Le titre dépasse 200 caractères.",
                        "Pas plus de 10 technologies.")));
        assertThat(sujets.count()).isEqualTo(avant);
    }

    @Test
    void unExportReimporteEstReconnuMaisSesSujetsExistentDeja() throws Exception {
        byte[] export = mockMvc.perform(get("/api/sujets/export/excel").with(responsable(respGlId)))
                .andReturn().getResponse().getContentAsByteArray();
        importer(export, true, respGlId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lignes").value(2))
                .andExpect(jsonPath("$.erreurs[*].messages[0]", contains(
                        "Ce sujet existe déjà pour Brahim Ousmane cette année.",
                        "Vous n'êtes pas responsable de la filière « RT » : seules GL sont acceptées.")));
    }

    @Test
    void unFichierIllisibleOuIncompletEstRefuse() throws Exception {
        importer(new byte[0], true, respGlId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le fichier est vide."));
        importer("titre;encadrant\nA;b@insta.td\n".getBytes(StandardCharsets.UTF_8), true, respGlId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("pas un classeur Excel lisible")));
        importer(classeur(new String[] {"Titre", "Domaine", "Description", "Objectifs"},
                ligne("A", "B", "C", "D")), true, respGlId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Colonnes introuvables : « Encadrant (e-mail) », « Étudiants »,"
                        + " « Filières ». La première ligne doit porter les intitulés du modèle."));
        importer(classeur(ENTETE), true, respGlId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le fichier ne contient aucun sujet sous la ligne d'en-tête."));

        String[][] trop = new String[ImportSujetsService.LIGNES_MAX + 1][];
        for (int i = 0; i < trop.length; i++) {
            trop[i] = ligne("Sujet " + i, "o.brahim@insta.td", "Génie logiciel", "1", "GL", "", "D", "O", "");
        }
        importer(classeur(ENTETE, trop), true, respGlId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le fichier contient plus de 500 sujets : découpez-le."));
    }

    @Test
    void lesFichiersSontReservesAuxResponsables() throws Exception {
        for (String role : List.of("ENSEIGNANT", "ETUDIANT", "ADMINISTRATEUR")) {
            RequestPostProcessor qui = role(role, auteurId);
            mockMvc.perform(get("/api/sujets/export/excel").with(qui)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/sujets/export/pdf").with(qui)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/sujets/import/modele").with(qui)).andExpect(status().isForbidden());
            mockMvc.perform(multipart("/api/sujets/import").file(fichier(classeur(ENTETE))).with(qui))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/sujets/export/excel")).andExpect(status().isUnauthorized());
    }

    @Test
    void deuxFichiersSontEgauxSiLeursOctetsLeSont() {
        ExportSujetsService.Fichier a = new ExportSujetsService.Fichier("a.pdf", new byte[] {1, 2, 3});
        ExportSujetsService.Fichier memes = new ExportSujetsService.Fichier("a.pdf", new byte[] {1, 2, 3});
        assertThat(a).isEqualTo(memes).hasSameHashCodeAs(memes)
                .isNotEqualTo(new ExportSujetsService.Fichier("a.pdf", new byte[] {1, 2}))
                .isNotEqualTo(new ExportSujetsService.Fichier("b.pdf", new byte[] {1, 2, 3}))
                .isNotEqualTo("a.pdf");
        assertThat(a).hasToString("Fichier[nom=a.pdf, 3 octets]");
        assertThat(new ExportSujetsService.Fichier("vide", null)).hasToString("Fichier[nom=vide, 0 octets]");
    }

    // ---------- Outils ----------

    private Utilisateur personne(String nom, String prenom, String email, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom, email, "x", role));
    }

    private Long filiere(String code, String nom, Departement d, Utilisateur responsable) {
        return filieres.save(new Filiere(code, nom, Niveau.LICENCE, d, responsable)).getId();
    }

    private Long proposer(String titre, Long... filiereIds) throws Exception {
        StringBuilder ids = new StringBuilder();
        for (Long id : filiereIds) {
            ids.append(ids.isEmpty() ? "" : ",").append(id);
        }
        String corps = """
                {"titre":"%s","description":"Une description","objectifs":"Des objectifs",
                 "domaine":"Génie logiciel","nbEtudiants":1,"filiereIds":[%s],"technologies":["Java"]}
                """.formatted(titre, ids);
        String reponse = mockMvc.perform(post("/api/sujets").with(role("ENSEIGNANT", auteurId))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private void soumettre(Long id) throws Exception {
        mockMvc.perform(post("/api/sujets/" + id + "/soumission").with(role("ENSEIGNANT", auteurId)))
                .andExpect(status().isOk());
    }

    private void decider(Long id, Long responsableId, String motif) throws Exception {
        if (motif == null) {
            mockMvc.perform(post("/api/sujets/" + id + "/validation").with(responsable(responsableId)))
                    .andExpect(status().isOk());
        } else {
            mockMvc.perform(post("/api/sujets/" + id + "/refus").with(responsable(responsableId))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"" + motif + "\"}"))
                    .andExpect(status().isOk());
        }
    }

    private ResultActions importer(byte[] contenu, boolean simulation, Long responsableId) throws Exception {
        return mockMvc.perform(multipart("/api/sujets/import").file(fichier(contenu))
                .param("simulation", String.valueOf(simulation))
                .with(responsable(responsableId)));
    }

    private static MockMultipartFile fichier(byte[] contenu) {
        return new MockMultipartFile("fichier", "sujets.xlsx", FichiersSujetsController.XLSX.toString(), contenu);
    }

    private static String[] ligne(String... valeurs) {
        return valeurs;
    }

    private static byte[] classeur(String[] entete, String[]... lignes) throws IOException {
        try (XSSFWorkbook c = new XSSFWorkbook()) {
            Sheet feuille = c.createSheet("Sujets");
            List<String[]> toutes = new ArrayList<>();
            toutes.add(entete);
            toutes.addAll(List.of(lignes));
            for (int r = 0; r < toutes.size(); r++) {
                Row row = feuille.createRow(r);
                String[] valeurs = toutes.get(r);
                for (int i = 0; i < valeurs.length; i++) {
                    row.createCell(i).setCellValue(valeurs[i]);
                }
            }
            return octets(c);
        }
    }

    private static byte[] octets(Workbook c) throws IOException {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        c.write(sortie);
        return sortie.toByteArray();
    }

    /** Toutes les lignes de la première feuille, telles qu'Excel les affiche. */
    private static List<List<String>> lire(byte[] octets) throws IOException {
        List<List<String>> lignes = new ArrayList<>();
        try (Workbook c = WorkbookFactory.create(new ByteArrayInputStream(octets))) {
            DataFormatter format = new DataFormatter(java.util.Locale.FRANCE);
            for (Row row : c.getSheetAt(0)) {
                List<String> valeurs = new ArrayList<>();
                for (int i = 0; i < row.getLastCellNum(); i++) {
                    valeurs.add(format.formatCellValue(row.getCell(i)));
                }
                lignes.add(valeurs);
            }
        }
        return lignes;
    }

    private static String texte(byte[] pdf) throws IOException {
        PdfReader lecteur = new PdfReader(pdf);
        try {
            PdfTextExtractor extracteur = new PdfTextExtractor(lecteur);
            StringBuilder sb = new StringBuilder();
            for (int p = 1; p <= lecteur.getNumberOfPages(); p++) {
                sb.append(extracteur.getTextFromPage(p)).append('\n');
            }
            return sb.toString();
        } finally {
            lecteur.close();
        }
    }

    private static RequestPostProcessor responsable(Long id) {
        return role("RESPONSABLE", id);
    }

    private static RequestPostProcessor role(String role, Long id) {
        return jwt().jwt(j -> j.subject(id.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
