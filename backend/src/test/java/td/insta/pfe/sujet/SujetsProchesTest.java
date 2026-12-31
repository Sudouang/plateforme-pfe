package td.insta.pfe.sujet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.similarite.MotsPonderes;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** US-57 : les sujets à comparer, montrés au responsable avant sa décision, et le seuil réglé par l'administrateur. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SujetsProchesTest {

    private static final String SERRE = "Serre connectée pour les tomates";
    private static final String DESCRIPTION = "Mesurer l'humidité du sol et la température de la serre.";
    private static final String SEUIL = "/api/admin/seuil-ressemblance";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoSpyBean
    private MotsPonderes mesure;

    private AnneeUniversitaire ancienne;
    private AnneeUniversitaire active;
    private Utilisateur admin;
    private Utilisateur auteur;
    private Utilisateur respGl;
    private Utilisateur respRt;
    private Utilisateur etudiant;
    private Filiere gl;
    private Filiere rt;
    private Sujet examine;

    @BeforeEach
    void preparer() {
        ancienne = garder(new AnneeUniversitaire("2024-2025", LocalDate.of(2024, 10, 1), LocalDate.of(2025, 7, 31)));
        active = garder(new AnneeUniversitaire("2025-2026", LocalDate.of(2025, 10, 1), LocalDate.of(2026, 7, 31)));
        admin = personne("admin", Role.ADMINISTRATEUR);
        auteur = personne("auteur", Role.ENSEIGNANT);
        respGl = personne("respgl", Role.RESPONSABLE);
        respRt = personne("resprt", Role.RESPONSABLE);
        etudiant = personne("etudiant", Role.ETUDIANT);
        Departement gi = garder(new Departement("GI", "Génie informatique"));
        gl = garder(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, respGl));
        rt = garder(new Filiere("RT", "Réseaux", Niveau.LICENCE, gi, respRt));
        examine = sujet(active, StatutSujet.SOUMIS, SERRE, gl);
        AnneesArchivees.rendreActive(em, jdbc, active, true);
    }

    @Test
    void unSujetPasseDitSIlADejaEteRealiseOuSeulementPropose() throws Exception {
        Sujet realise = sujet(ancienne, StatutSujet.AFFECTE, "Une serre à tomates connectée", rt);
        projet(ancienne, realise);
        sujet(ancienne, StatutSujet.VALIDE, "Tomates sous serre connectée", gl);
        sujet(ancienne, StatutSujet.VALIDE, "Calcul de la paie", "Éditer les bulletins.", gl);

        proches(examine).andExpect(status().isOk())
                .andExpect(jsonPath("$.passes.total").value(2))
                .andExpect(jsonPath("$.passes.sujets[*].situation", containsInAnyOrder("REALISE", "JAMAIS_REALISE")))
                .andExpect(jsonPath("$.passes.sujets[?(@.situation == 'REALISE')].filieres[0]", contains("RT")))
                .andExpect(jsonPath("$.passes.sujets[?(@.situation == 'REALISE')].id",
                        contains(realise.getId().intValue())))
                .andExpect(jsonPath("$.passes.sujets[*].annee", everyItem(containsString("2024-2025"))))
                .andExpect(jsonPath("$.passes.sujets[0].mots", hasItem("connectée")))
                .andExpect(jsonPath("$.annee.total").value(0))
                // Ni score, ni nom d'étudiant.
                .andExpect(content().string(not(containsString("score"))))
                .andExpect(content().string(not(containsString("Nom-etudiant"))));
        nombres(respGl).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].sujetId").value(examine.getId()))
                .andExpect(jsonPath("$[0].nombre").value(2));
    }

    @Test
    void lAnneeActiveEstAPartEtLesSujetsSoumisDesAutresFilieresSontCaches() throws Exception {
        sujet(active, StatutSujet.VALIDE, SERRE + " cerises", rt);
        sujet(active, StatutSujet.SOUMIS, SERRE + " anciennes", gl, rt);
        projet(active, sujet(active, StatutSujet.AFFECTE, SERRE + " vertes", rt));
        sujet(active, StatutSujet.SOUMIS, SERRE + " secrètes", rt);
        sujet(active, StatutSujet.BROUILLON, SERRE + " brouillon", gl);
        sujet(active, StatutSujet.REFUSE, SERRE + " refusée", gl);
        sujet(ancienne, StatutSujet.SOUMIS, SERRE + " oubliée", gl);
        sujet(ancienne, StatutSujet.REFUSE, SERRE + " abandonnée", gl);

        proches(examine).andExpect(jsonPath("$.passes.total").value(0))
                .andExpect(jsonPath("$.annee.sujets[*].situation",
                        containsInAnyOrder("PROPOSE", "EN_ATTENTE", "ATTRIBUE")))
                .andExpect(content().string(not(containsString("secrètes"))))
                .andExpect(jsonPath("$.annee.sujets[*].id", not(hasItem(examine.getId().intValue()))));
    }

    /** US-80 : la copie d'un projet repris est ignorée, l'original y est déjà ; un projet d'avant la plateforme reste. */
    @Test
    void laCopieDUneRepriseEstIgnoreeMaisPasUnProjetDAvantLaPlateforme() throws Exception {
        Sujet original = sujet(ancienne, StatutSujet.AFFECTE, SERRE, gl);
        Projet premier = projet(ancienne, original);
        Sujet copie = garder(Sujet.copiePourReprise(original, auteur, active, gl, 1));
        garder(Projet.reprendre(premier, garder(new Groupe(active, gl, etudiant)), copie, respGl, Instant.now()));
        Sujet anterieur = garder(Sujet.anterieur(auteur, active, contenu(SERRE, DESCRIPTION, gl), null));
        garder(Projet.anterieur("2022-2023", garder(new Groupe(active, gl, personne("autre", Role.ETUDIANT))),
                anterieur, respGl, Instant.now()));

        proches(examine)
                .andExpect(jsonPath("$.passes.sujets[*].id", contains(original.getId().intValue())))
                .andExpect(jsonPath("$.annee.sujets[*].id", contains(anterieur.getId().intValue())));
    }

    @Test
    void auDelaDeVingtSujetsSeulLeNombreEstDonne() throws Exception {
        IntStream.range(0, 23).forEach(i -> sujet(ancienne, StatutSujet.VALIDE, SERRE, gl));
        proches(examine).andExpect(jsonPath("$.passes.total").value(23))
                .andExpect(jsonPath("$.passes.sujets", hasSize(20)));
    }

    @Test
    void sansSujetProcheLaReponseEstVide() throws Exception {
        proches(examine).andExpect(status().isOk()).andExpect(jsonPath("$.passes.sujets", empty()))
                .andExpect(jsonPath("$.annee.sujets", empty()));
        nombres(respGl).andExpect(jsonPath("$", empty()));
        nombres(respRt).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
    }

    @Test
    void seulLeResponsableConcerneVoitLesSujetsAComparer() throws Exception {
        for (Role role : List.of(Role.ENSEIGNANT, Role.ETUDIANT, Role.ADMINISTRATEUR, Role.ENCADRANT_EXTERNE)) {
            mockMvc.perform(get(adresse(examine)).with(avec(auteur, role))).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/sujets/a-valider/proches").with(avec(auteur, role)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(adresse(examine))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(adresse(examine)).with(avec(respRt, Role.RESPONSABLE))).andExpect(status().isNotFound());
        proches(sujet(active, StatutSujet.VALIDE, SERRE, gl)).andExpect(status().isNotFound());
    }

    @Test
    void siLeCalculEchoueLaValidationEtLImportRestentPossibles() throws Exception {
        doThrow(new IllegalStateException("panne fictive")).when(mesure).indexer(any());
        byte[] fichier = classeur("Une autre serre");
        importer(fichier, true).andExpect(status().isOk()).andExpect(jsonPath("$.sujets", hasSize(1)))
                .andExpect(jsonPath("$.comparaison", nullValue()));
        importer(fichier, false).andExpect(status().isOk()).andExpect(jsonPath("$.importe").value(true));
        mockMvc.perform(post("/api/sujets/" + examine.getId() + "/validation").with(avec(respGl, Role.RESPONSABLE)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("VALIDE"));
    }

    @Test
    void lApercuDeLImportCompareAussiLesLignesEntreElles() throws Exception {
        sujet(ancienne, StatutSujet.VALIDE, SERRE, rt);
        importer(classeur("Serre à tomates", "Une serre connectée", "Paie"), true).andExpect(status().isOk())
                .andExpect(jsonPath("$.comparaison[*].ligne", contains(2, 3)))
                .andExpect(jsonPath("$.comparaison[0].comparaison.fichier.sujets[*].ligne", contains(3)))
                .andExpect(jsonPath("$.comparaison[1].comparaison.fichier.sujets[*].ligne", contains(2)))
                .andExpect(jsonPath("$.comparaison[0].comparaison.passes.total").value(1))
                .andExpect(jsonPath("$.comparaison[0].comparaison.annee.sujets[*].id",
                        contains(examine.getId().intValue())))
                .andExpect(jsonPath("$.sujets[0].texte").doesNotExist());
    }

    // ---------- Seuil ----------

    @Test
    void lAdministrateurRegleLeSeuilEtLeJournalLeNote() throws Exception {
        sujet(ancienne, StatutSujet.VALIDE, "Paie des ouvriers de la serre", "Calculer les salaires.", gl);
        mockMvc.perform(get(SEUIL).with(avec(admin, Role.ADMINISTRATEUR))).andExpect(status().isOk())
                .andExpect(jsonPath("$.seuil").value(9)).andExpect(jsonPath("$.conseille").value(9))
                .andExpect(jsonPath("$.minimum").value(5)).andExpect(jsonPath("$.maximum").value(50));
        proches(examine).andExpect(jsonPath("$.passes.total").value(1));

        regler(50).andExpect(status().isOk()).andExpect(jsonPath("$.seuil").value(50));
        proches(examine).andExpect(jsonPath("$.passes.total").value(0));
        regler(50).andExpect(status().isOk());
        regler(9).andExpect(status().isOk());

        em.flush();
        assertThat(jdbc.queryForList("select action || ' | ' || filieres || ' | ' || detail from journal_action"
                + " order by id", String.class)).containsExactly(
                        "SEUIL_SUJETS_MODIFIE | Toutes | De 9 % à 50 %.", "SEUIL_SUJETS_MODIFIE | Toutes | De 50 % à 9 %.");
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 0, 4, 51, 100 })
    void unSeuilHorsLimitesEstRefuse(int seuil) throws Exception {
        regler(seuil).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Le seuil doit être compris entre 5 et 50 %."));
    }

    @Test
    void leSeuilNeSeChangePasSansAnneeActive() throws Exception {
        AnneesArchivees.rendreActive(em, jdbc, active, false);
        regler(12).andExpect(status().isConflict());
        mockMvc.perform(get(SEUIL).with(avec(admin, Role.ADMINISTRATEUR))).andExpect(jsonPath("$.seuil").value(9));
    }

    @Test
    void seulLAdministrateurRegleLeSeuil() throws Exception {
        for (Role role : List.of(Role.RESPONSABLE, Role.ENSEIGNANT, Role.ETUDIANT, Role.ENCADRANT_EXTERNE)) {
            mockMvc.perform(get(SEUIL).with(avec(respGl, role))).andExpect(status().isForbidden());
            mockMvc.perform(put(SEUIL).with(avec(respGl, role)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"seuil\":12}")).andExpect(status().isForbidden());
        }
    }

    // ---------- Outils ----------

    private ResultActions proches(Sujet s) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get(adresse(s)).with(avec(respGl, Role.RESPONSABLE)));
    }

    private ResultActions nombres(Utilisateur qui) throws Exception {
        em.flush();
        em.clear();
        return mockMvc.perform(get("/api/sujets/a-valider/proches").with(avec(qui, Role.RESPONSABLE)));
    }

    private ResultActions regler(int seuil) throws Exception {
        return mockMvc.perform(put(SEUIL).with(avec(admin, Role.ADMINISTRATEUR))
                .contentType(MediaType.APPLICATION_JSON).content("{\"seuil\":" + seuil + "}"));
    }

    private ResultActions importer(byte[] fichier, boolean simulation) throws Exception {
        return mockMvc.perform(multipart("/api/sujets/import")
                .file(new MockMultipartFile("fichier", "sujets.xlsx", FichiersSujetsController.XLSX.toString(), fichier))
                .param("simulation", String.valueOf(simulation)).with(avec(respGl, Role.RESPONSABLE)));
    }

    /** Un classeur d'une ligne par titre ; seule la paie n'a pas la description de la serre. */
    private byte[] classeur(String... titres) throws IOException {
        try (XSSFWorkbook c = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            Sheet f = c.createSheet();
            remplir(f.createRow(0), "Titre", "Encadrant (e-mail)", "Domaine", "Étudiants", "Filières", "Description",
                    "Objectifs");
            for (String titre : titres) {
                remplir(f.createRow(f.getLastRowNum() + 1), titre, auteur.getEmail(), "Génie logiciel", "1", "GL",
                        "Paie".equals(titre) ? "Éditer les bulletins." : DESCRIPTION,
                        "Paie".equals(titre) ? "Calculer les salaires." : "Livrer un prototype.");
            }
            c.write(sortie);
            return sortie.toByteArray();
        }
    }

    private static void remplir(Row ligne, String... valeurs) {
        for (int i = 0; i < valeurs.length; i++) {
            ligne.createCell(i).setCellValue(valeurs[i]);
        }
    }

    private static String adresse(Sujet s) {
        return "/api/sujets/" + s.getId() + "/proches";
    }

    private static RequestPostProcessor avec(Utilisateur qui, Role role) {
        return jwt().jwt(j -> j.subject(String.valueOf(qui.getId())))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private Sujet sujet(AnneeUniversitaire annee, StatutSujet statut, String titre, Filiere... filieres) {
        return sujet(annee, statut, titre, DESCRIPTION, filieres);
    }

    private Sujet sujet(AnneeUniversitaire annee, StatutSujet statut, String titre, String description,
            Filiere... filieres) {
        Sujet s = garder(new Sujet(em.getReference(Utilisateur.class, auteur.getId()),
                em.getReference(AnneeUniversitaire.class, annee.getId()), contenu(titre, description, filieres)));
        em.flush();
        jdbc.update("update sujet set statut = ?, date_soumission = current_timestamp where id = ?", statut.name(),
                s.getId());
        return s;
    }

    private static Sujet.Contenu contenu(String titre, String description, Filiere... filieres) {
        return new Sujet.Contenu(titre, description, "Livrer un prototype.", null, "Génie logiciel", 1,
                List.of(filieres), List.of());
    }

    private Projet projet(AnneeUniversitaire annee, Sujet s) {
        return garder(new Projet(garder(new Groupe(annee, gl, etudiant)), s));
    }

    private Utilisateur personne(String cle, Role role) {
        return garder(new Utilisateur("Nom-" + cle, "Prénom", cle + "@insta.example", "x", role));
    }

    private <E> E garder(E entite) {
        em.persist(entite);
        return entite;
    }
}
