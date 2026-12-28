package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fichier;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.commun.pdf.LogoInsta;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-46 : le planning publié en PDF, une page par jour et par salle, avec le logo de l'INSTA (H-30).
 *
 * <p>Le scénario, en RT : le lundi, salle A, dix soutenances de 7 h 00 à 16 h 00, assez pour
 * déborder sur une deuxième page, dont un titre de 200 caractères ; salle B, « Supervision réseau »
 * à 9 h 00, encadrée par Nour, encadrante externe invitée ; le mardi, salle A, « Routage » à 8 h 00.
 * « Capteurs », de Hawa, n'est pas placé. En IG, le même lundi, la salle A sert aussi, à 17 h 00 :
 * « Base de données ».
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ExportPlanningPdfTest {

    private static final String TITRE_LONG = ("Conception et déploiement d'une plateforme de supervision des "
            + "réseaux de capteurs sans fil pour le suivi de la qualité de l'eau des forages ruraux de la province "
            + "du Ouaddaï, avec alertes par SMS et tableau de bord").substring(0, 200);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private PlanningRepository plannings;

    @Autowired
    private PerimetreFilieres perimetre;

    @Autowired
    private EntityManager em;

    @MockitoBean
    private JavaMailSender serveur;

    @MockitoBean
    private Clock horloge;

    private Utilisateur responsable;
    private Utilisateur responsableIg;
    private Utilisateur admin;
    private Utilisateur kaltouma;
    private Utilisateur mariam;
    private Utilisateur idriss;
    private Utilisateur nour;
    private Utilisateur hawa;
    private Filiere rt;
    private Filiere ig;
    private AnneeUniversitaire annee;
    private LocalDate lundi;
    private Instant edition;
    private PeriodeSoutenance periodeRt;
    private PeriodeSoutenance periodeIg;
    private Salle salleA;
    private final Map<String, Creneau> creneaux = new java.util.HashMap<>();

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        responsableIg = utilisateurs.save(new Utilisateur("Abakar", "Halimé", "h.abakar@insta.example", "x",
                Role.RESPONSABLE));
        admin = utilisateurs.save(new Utilisateur("Admin", "Fictif", "admin@insta.example", "x", Role.ADMINISTRATEUR));
        kaltouma = personne("Djibrine", "Kaltouma", Role.ENSEIGNANT);
        mariam = personne("Moussa", "Mariam", Role.ENSEIGNANT);
        idriss = personne("Saleh", "Idriss", Role.ENSEIGNANT);
        nour = utilisateurs.save(new Utilisateur("Hissein", "Nour", "n.hissein@entreprise.example", "x",
                Role.ENCADRANT_EXTERNE));
        hawa = personne("Ahmat", "Hawa", Role.ETUDIANT);
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        ig = filieres.save(new Filiere("IG", "Informatique de gestion", Niveau.LICENCE, gi, responsableIg));
        LocalDate debut = Fuseau.aujourdhui().minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                debut.plusDays(300)));
        annee = annees.findByActiveTrue().orElseThrow();
        lundi = debut.plusDays(7).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        edition = lundi.minusDays(2).atTime(14, 5).atZone(Fuseau.TCHAD).toInstant();
        when(horloge.instant()).thenReturn(edition);
        periodeRt = periode(rt);
        periodeIg = periode(ig);
        salleA = salle("Salle A");
    }

    @Test
    void unePageParJourEtParSalleAvecLeLogoEtLesSoutenancesParHeure() throws Exception {
        long id = scenario(true);

        byte[] pdf = exporter(responsable, id).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PDF_VALUE))
                .andExpect(header().string("Content-Disposition",
                        containsString("planning-RT-" + annee.getLibelle() + ".pdf")))
                .andReturn().getResponse().getContentAsByteArray();

        List<String> brutes = pages(pdf);
        List<String> pages = brutes.stream().map(ExportPlanningPdfTest::plat).toList();
        assertThat(pages).hasSize(4);
        String jourLundi = capitale(lundi);
        String jourMardi = capitale(lundi.plusDays(1));
        assertThat(pages.get(0)).contains(jourLundi, "Salle A").doesNotContain("(suite)");
        assertThat(pages.get(1)).contains(jourLundi, "Salle A (suite)");
        assertThat(pages.get(2)).contains(jourLundi, "Salle B");
        assertThat(pages.get(3)).contains(jourMardi, "Salle A");
        Instant publieLe = plannings.findById(id).orElseThrow().getPublieLe();
        for (int i = 0; i < pages.size(); i++) {
            String page = pages.get(i);
            assertThat(page).contains("Institut National Supérieur des Sciences et Techniques d'Abéché",
                    "Soutenances de projets de fin d'études – année " + annee.getLibelle(),
                    "Filière RT – Réseaux et télécommunications", "Soutenances de la filière RT uniquement",
                    "Heure", "Projet", "Étudiant(s)", "Jury",
                    "publié le " + Formats.date(publieLe.atZone(Fuseau.TCHAD).toLocalDate()),
                    "édité le " + Formats.date(lundi.minusDays(2)) + " à 14 h 05",
                    "page " + (i + 1) + " sur 4");
            // Rien que la feuille affichée ne doit montrer.
            assertThat(page).doesNotContain("@", "Capteurs", "Hawa", "Aucune place", "Base de données", "IG –",
                    "Brahim Oumar", "pénalité");
        }
        // Le logo sur chaque page : l'image et son masque de transparence.
        assertThat(images(pdf)).hasSize(4).allSatisfy(n -> assertThat(n).isPositive());

        // Salle A le lundi : par heure, et l'en-tête du tableau se répète sur la page suivante.
        String salleALundi = brutes.get(0) + brutes.get(1);
        List<Integer> positions = new ArrayList<>();
        for (int h = 7; h <= 16; h++) {
            positions.add(salleALundi.indexOf(h + " h 00\n"));
        }
        assertThat(positions).doesNotContain(-1).isSorted();
        assertThat(sansBlancs(salleALundi)).contains(sansBlancs(TITRE_LONG));
        assertThat(pages.get(0)).contains("Président : Kaltouma Djibrine", "Rapporteur : Mariam Moussa",
                "Encadrant : Idriss Saleh", "à 8 h 00");

        assertThat(pages.get(2)).contains("Supervision réseau", "Moussa Adoum", "Invité(e) : Nour Hissein, encadrant du "
                + "projet", "Examinateur : Idriss Saleh");
        assertThat(pages.get(3)).contains("Routage", "Zara Hassan");
    }

    @Test
    void desNomsDeSalleEtDeFiliereLongsNeRecouvrentJamaisLeTableau() throws Exception {
        long id = scenario(true);
        // 100 caractères pour la salle, 150 pour la filière : les longueurs maximales en base.
        String salle = "Laboratoire de réseaux et télécommunications, bâtiment des sciences de l'ingénieur, premier étage AB";
        String filiere = "Réseaux et télécommunications, option administration des systèmes, sécurité des infrastructures, "
                + "radiocommunications et objets connectés en industries";
        assertThat(salle).hasSize(100);
        assertThat(filiere).hasSize(150);
        em.createNativeQuery("update salle set nom = ? where id = ?").setParameter(1, salle)
                .setParameter(2, salleA.getId()).executeUpdate();
        em.createNativeQuery("update filiere set nom = ? where id = ?").setParameter(1, filiere)
                .setParameter(2, rt.getId()).executeUpdate();
        em.clear();

        byte[] pdf = exporter(responsable, id).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();

        List<String> pages = pages(pdf).stream().map(ExportPlanningPdfTest::plat).toList();
        // Salle A le lundi déborde : page 1, puis sa suite ; la page 3 (salle B) garde un nom court.
        assertThat(pages.get(0)).contains(salle).doesNotContain("(suite)");
        assertThat(pages.get(1)).contains(salle + " (suite)");
        assertThat(pages.get(0)).contains("Filière RT – " + filiere);
        for (int page : List.of(1, 2, 4)) {
            float basDuNom = bas(pdf, page, "étage AB");
            float hautDuTableau = haut(pdf, page, "Heure");
            assertThat(basDuNom).as("page %d : le nom de la salle reste au-dessus du tableau", page)
                    .isGreaterThan(hautDuTableau + 6);
        }
        // Le nom n'est jamais coupé : chaque mot est sur la page, et rien ne passe sous le pied de page.
        assertThat(sansBlancs(pages.get(1))).contains(sansBlancs(salle + " (suite)"));
    }

    @Test
    void unNomCourtGardeLaMiseEnPageHabituelle() throws Exception {
        long id = scenario(true);
        byte[] pdf = exporter(responsable, id).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray();
        // Avec des noms courts, l'en-tête du tableau reste à sa place d'avant l'US-46 corrigée (y = 597,6),
        // sur chaque page : la marge haute habituelle, moins la marge intérieure de la cellule.
        assertThat(ExportPlanningService.MARGE_HAUTE).isEqualTo(232);
        for (int page = 1; page <= 4; page++) {
            assertThat(haut(pdf, page, "Heure")).as("page %d", page)
                    .isCloseTo(597.616f, org.assertj.core.data.Offset.offset(0.01f));
        }
    }

    @Test
    void uneSalleQuePartagentDeuxFilieresNeMontreQueLaFiliereDuPlanning() throws Exception {
        scenario(true);
        long idIg = plannings.findAll().stream().filter(p -> p.getFiliere().getId().equals(ig.getId())).findFirst()
                .orElseThrow().getId();

        List<String> pagesIg = pages(exporter(responsableIg, idIg).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray()).stream().map(ExportPlanningPdfTest::plat).toList();

        assertThat(pagesIg).hasSize(1);
        assertThat(pagesIg.getFirst()).contains("Soutenances de la filière IG uniquement", "Salle A", "Base de données",
                "17 h 00", "page 1 sur 1").doesNotContain("Annuaire", "Supervision", "filière RT");
    }

    @Test
    void lesCaracteresAbsentsDeLaPoliceDeviennentUnPointDInterrogationSignale(CapturedOutput sortie)
            throws Exception {
        long id = scenario(true);
        Planning planning = plannings.findById(id).orElseThrow();
        Sujet sujet = planning.getSoutenances().getFirst().getProjet().getSujet();
        em.createNativeQuery("update sujet set titre = ? where id = ?")
                .setParameter(1, "Latence\u202F≤\u202F5\u00A0ms, nœud‑relais et حمد")
                .setParameter(2, sujet.getId()).executeUpdate();
        em.clear();

        String texte = String.join("\n", pages(exporter(responsable, id).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray()));

        // L'espace fine insécable est devenue une espace insécable, extraite comme un blanc.
        assertThat(plat(texte)).contains("Latence ? 5 ms, nœud-");
        assertThat(sansBlancs(texte)).contains("Latence?5ms,nœud-relaiset???");
        assertThat(sortie.getOut()).contains("U+0645", "U+062D", "U+062F", "U+2264")
                .doesNotContain("Latence", "nœud");
        // Une seule fois par document, pas une par passe.
        assertThat(sortie.getOut().split("U\\+2264", -1)).hasSize(2);
    }

    @Test
    void unBrouillonOuUnePublicationRetireeNeSExportentPasPuisUneNouvellePublicationSi() throws Exception {
        long id = scenario(false);
        exporter(responsable, id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Seul un planning publié s'exporte en PDF : le planning de RT est "
                        + "un brouillon. Publiez-le d'abord."));

        Planning planning = plannings.findById(id).orElseThrow();
        planning.publier(responsable);
        em.flush();
        exporter(responsable, id).andExpect(status().isOk());

        planning.retirerPublication();
        em.flush();
        exporter(responsable, id).andExpect(status().isConflict());

        planning.publier(responsable);
        em.flush();
        exporter(responsable, id).andExpect(status().isOk());
    }

    @Test
    void sansAucuneSoutenancePlaceeLeMessageRemplaceUnPdfVide() throws Exception {
        Planning planning = new Planning(rt, annee, Algorithme.GLOUTON, 0, responsable);
        Projet capteurs = projet(rt, idriss, "Capteurs", new Groupe(annee, rt, hawa));
        planning.ajouter(new SoutenanceNonPlacee(planning, capteurs, new DiagnosticNonPlacees.Constat(
                capteurs.getId(), CauseNonPlacement.ENCADRANT_INDISPONIBLE, new Repartition(Map.of()), "Aucune place.")));
        planning.publier(responsable);
        em.persist(planning);
        em.flush();

        exporter(responsable, planning.getId()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Le planning de RT ne contient aucune soutenance placée : le PDF "
                        + "serait vide. Retirez la publication pour placer des soutenances, puis publiez à nouveau."));
    }

    @Test
    void seulsLeResponsableDeLaFiliereEtLAdministrateurExportent() throws Exception {
        long id = scenario(true);

        exporter(responsable, id).andExpect(status().isOk());
        exporter(admin, id).andExpect(status().isOk());
        // Le responsable d'une autre filière : 404, pour ne rien révéler.
        exporter(responsableIg, id).andExpect(status().isNotFound());
        for (Utilisateur u : List.of(hawa, kaltouma, nour)) {
            exporter(u, id).andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/plannings/" + id + "/pdf")).andExpect(status().isUnauthorized());
        exporter(responsable, 999_999L).andExpect(status().isNotFound());
    }

    @Test
    void sansLogoLePdfEstQuandMemeProduit(CapturedOutput sortie) throws Exception {
        long id = scenario(true);
        ExportPlanningService sansLogo = new ExportPlanningService(plannings, perimetre, horloge,
                new LogoInsta("pdf/absent.png"));

        Fichier f = sansLogo.pdf(responsable.getId(), id);

        assertThat(pages(f.contenu())).hasSize(4).allSatisfy(p -> assertThat(p).contains("filière RT uniquement"));
        assertThat(images(f.contenu())).containsOnly(0);
        assertThat(sortie.getOut()).contains("Logo de l'INSTA introuvable (pdf/absent.png)");
        // Un fichier qui n'est pas une image : même chose.
        assertThat(new LogoInsta("application.yml").image()).isEmpty();
        assertThat(new LogoInsta().image()).isPresent();
    }

    @Test
    void leServiceVerifieLePerimetreAvantDeLireLePlanning() {
        long id = scenario(true);
        ExportPlanningService service = new ExportPlanningService(plannings, perimetre, horloge, new LogoInsta());
        assertThatThrownBy(() -> service.pdf(responsableIg.getId(), id)).isInstanceOf(ResponseStatusException.class);
        assertThat(ExportPlanningService.nomDeFichier("R/T é")).isEqualTo("RT");
        assertThat(ExportPlanningService.nomDeFichier("ééé")).isEqualTo("filiere");
    }

    // ---------------------------------------------------------------------------------------------

    private long scenario(boolean publier) {
        Planning planning = new Planning(rt, annee, Algorithme.GLOUTON, 0, responsable);
        Salle b = salle("Salle B");
        // Ajoutées dans le désordre : le PDF les trie par heure.
        int[] heures = {12, 7, 15, 9, 8, 16, 10, 11, 14, 13};
        for (int h : heures) {
            Utilisateur etudiant = personne("Etudiant" + h, "Essai", Role.ETUDIANT);
            String titre = h == 10 ? TITRE_LONG : "Projet de " + h + " h";
            Projet projet = h == 8
                    ? projet(rt, idriss, "Annuaire LDAP", GroupesEssai.binome(annee, rt, etudiant,
                            personne("Ali", "Fatimé", Role.ETUDIANT)))
                    : projet(rt, idriss, titre, new Groupe(annee, rt, etudiant));
            planning.ajouter(soutenance(planning, projet, creneau(periodeRt, lundi, h), salleA, RoleJury.ENCADRANT,
                    idriss));
        }
        Projet supervision = projet(rt, nour, "Supervision réseau",
                new Groupe(annee, rt, personne("Adoum", "Moussa", Role.ETUDIANT)));
        planning.ajouter(soutenance(planning, supervision, creneau(periodeRt, lundi, 9), b, RoleJury.EXAMINATEUR, idriss));
        Projet routage = projet(rt, idriss, "Routage", new Groupe(annee, rt, personne("Hassan", "Zara", Role.ETUDIANT)));
        planning.ajouter(soutenance(planning, routage, creneau(periodeRt, lundi.plusDays(1), 8), salleA,
                RoleJury.ENCADRANT, idriss));
        Projet capteurs = projet(rt, idriss, "Capteurs", new Groupe(annee, rt, hawa));
        planning.ajouter(new SoutenanceNonPlacee(planning, capteurs, new DiagnosticNonPlacees.Constat(
                capteurs.getId(), CauseNonPlacement.ENCADRANT_INDISPONIBLE, new Repartition(Map.of()), "Aucune place.")));
        if (publier) {
            planning.publier(responsable);
        }
        em.persist(planning);

        Planning planningIg = new Planning(ig, annee, Algorithme.GLOUTON, 0, responsableIg);
        Projet bases = projet(ig, idriss, "Base de données",
                new Groupe(annee, ig, personne("Issa", "Haoua", Role.ETUDIANT)));
        planningIg.ajouter(soutenance(planningIg, bases, creneau(periodeIg, lundi, 17), salleA, RoleJury.ENCADRANT,
                idriss));
        planningIg.publier(responsableIg);
        em.persist(planningIg);
        em.flush();
        em.clear();
        return planning.getId();
    }

    private Soutenance soutenance(Planning planning, Projet projet, Creneau creneau, Salle salle, RoleJury roleTroisieme,
            Utilisateur troisieme) {
        Soutenance s = new Soutenance(planning, projet, creneau, salle);
        s.ajouterMembre(kaltouma, RoleJury.PRESIDENT);
        s.ajouterMembre(mariam, RoleJury.RAPPORTEUR);
        s.ajouterMembre(troisieme, roleTroisieme);
        return s;
    }

    private PeriodeSoutenance periode(Filiere filiere) {
        PeriodeSoutenance p = new PeriodeSoutenance(filiere, annee, new Reglages(lundi, lundi.plusDays(1),
                LocalTime.of(7, 0), LocalTime.of(18, 0), 60, Set.of(DayOfWeek.values()), null, null), admin);
        em.persist(p);
        return p;
    }

    /** Le créneau de cette heure, créé s'il n'existe pas : deux salles partagent le même créneau. */
    private Creneau creneau(PeriodeSoutenance periode, LocalDate jour, int heure) {
        return creneaux.computeIfAbsent(periode.getId() + " " + jour + " " + heure, k -> {
            Creneau c = new Creneau(periode, new Plage(jour, LocalTime.of(heure, 0), LocalTime.of(heure + 1, 0)));
            em.persist(c);
            return c;
        });
    }

    private Salle salle(String nom) {
        Salle s = new Salle(nom, 30, null);
        em.persist(s);
        return s;
    }

    private Projet projet(Filiere filiere, Utilisateur encadrant, String titre, Groupe groupe) {
        Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(filiere), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return projets.save(new Projet(groupes.save(groupe), sujets.save(s)));
    }

    private Utilisateur personne(String nom, String prenom, Role role) {
        return utilisateurs.save(new Utilisateur(nom, prenom,
                prenom.toLowerCase() + "." + nom.toLowerCase() + "@insta.example", "x", role));
    }

    private ResultActions exporter(Utilisateur u, long planningId) throws Exception {
        return mockMvc.perform(get("/api/plannings/" + planningId + "/pdf").with(role(u)));
    }

    private static RequestPostProcessor role(Utilisateur u) {
        return jwt().jwt(j -> j.subject(u.getId().toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
    }

    private static String capitale(LocalDate jour) {
        String s = java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", java.util.Locale.FRENCH)
                .format(jour);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Le texte sur une seule ligne, sans tenir compte des retours à la ligne dans les cellules. */
    private static String plat(String s) {
        return s.replaceAll("[\\s\u00A0]+", " ");
    }

    private static String sansBlancs(String s) {
        return s.replaceAll("[\\s\u00A0]+", "");
    }

    /** Les coordonnées du premier passage du motif sur la page : [x gauche, y bas, x droit, y haut]. */
    private static float[] boite(byte[] pdf, int page, String motif) throws IOException {
        try (PdfReader lecteur = new PdfReader(pdf)) {
            List<org.openpdf.text.pdf.parser.MatchedPattern> trouves = new org.openpdf.text.pdf.parser.PdfTextLocator(
                    lecteur).searchPage(page, java.util.regex.Pattern.quote(motif));
            assertThat(trouves).as("« %s » sur la page %d", motif, page).isNotEmpty();
            return trouves.getFirst().getMatchedBBox();
        }
    }

    private static float bas(byte[] pdf, int page, String motif) throws IOException {
        float[] b = boite(pdf, page, motif);
        return Math.min(b[1], b[3]);
    }

    private static float haut(byte[] pdf, int page, String motif) throws IOException {
        float[] b = boite(pdf, page, motif);
        return Math.max(b[1], b[3]);
    }

    static List<String> pages(byte[] pdf) throws IOException {
        try (PdfReader lecteur = new PdfReader(pdf)) {
            PdfTextExtractor extracteur = new PdfTextExtractor(lecteur);
            List<String> pages = new ArrayList<>();
            for (int p = 1; p <= lecteur.getNumberOfPages(); p++) {
                pages.add(extracteur.getTextFromPage(p));
            }
            return pages;
        }
    }

    /** Le nombre d'images de chaque page. */
    private static List<Integer> images(byte[] pdf) throws IOException {
        try (PdfReader lecteur = new PdfReader(pdf)) {
            List<Integer> n = new ArrayList<>();
            for (int p = 1; p <= lecteur.getNumberOfPages(); p++) {
                PdfDictionary ressources = lecteur.getPageN(p).getAsDict(PdfName.RESOURCES);
                PdfDictionary objets = ressources == null ? null : ressources.getAsDict(PdfName.XOBJECT);
                n.add(objets == null ? 0 : objets.size());
            }
            return n;
        }
    }
}
