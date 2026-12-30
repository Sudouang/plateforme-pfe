package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeCritere;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeGrille;
import td.insta.pfe.evaluation.NotesDtos.DemandeNote;
import td.insta.pfe.evaluation.NotesDtos.DemandeNotes;
import td.insta.pfe.evaluation.PublicationResultatsDtos.DemandePublication;
import td.insta.pfe.evaluation.ResultatsDtos.DemandeAnnulation;
import td.insta.pfe.evaluation.ResultatsDtos.DemandeValidation;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-50 : la première note et la modification de la grille au même moment, puis deux fenêtres du même
 * juré. US-52 : la saisie et la validation, deux validations, deux annulations, la publication. Tout se passe sur des transactions réellement validées. Le second attend toujours la fin du premier, puis
 * reçoit un 409. Sans transaction de test : les données sont effacées après chaque test.
 */
@SpringBootTest
class NotesConcurrentesTest {

    private static final String ANNEE = "(select id from annee_universitaire where libelle = '2095-2096')";

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private NotesService notes;

    @Autowired
    private GrilleEvaluationService grilles;

    @Autowired
    private ValidationNotesService validations;

    @Autowired
    private PublicationResultatsService publications;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    private final ExecutorService fil = Executors.newSingleThreadExecutor();
    private Long admin;
    private Long jure;
    private Long filiere;
    private Long soutenance;
    private Long critere;

    @BeforeEach
    void preparer() {
        transaction.executeWithoutResult(t -> {
            Utilisateur a = compte("admin", Role.ADMINISTRATEUR);
            Utilisateur j = compte("jure", Role.ENSEIGNANT);
            Utilisateur e = compte("etudiant", Role.ETUDIANT);
            Departement d = garder(new Departement("NOTC", "Département d'essai"));
            Filiere f = garder(new Filiere("NOTC", "Filière d'essai", Niveau.LICENCE, d, null));
            LocalDate debut = Fuseau.aujourdhui().minusDays(30);
            AnneeUniversitaire annee = garder(new AnneeUniversitaire("2095-2096", debut, debut.plusDays(300)));
            em.flush();
            jdbc.update("update annee_universitaire set active = true where libelle = '2095-2096'");
            em.refresh(annee);
            Sujet s = new Sujet(j, annee, new Sujet.Contenu("Annuaire", "Une description", "Des objectifs", null,
                    "Réseaux", 2, List.of(f), List.of("Linux")));
            s.soumettre();
            s.valider(a);
            Projet p = garder(new Projet(garder(new Groupe(annee, f, e)), garder(s)));
            soutenance = PlanningsEssai.avecJury(em, f, annee, p, a, Map.of(RoleJury.ENCADRANT, j), true);
            GrilleEvaluation g = garder(new GrilleEvaluation(f, annee, a,
                    List.of(new LigneGrille(null, "Rapport", 100))));
            em.flush();
            critere = g.getCriteres().getFirst().getId();
            admin = a.getId();
            jure = j.getId();
            filiere = f.getId();
        });
    }

    @AfterEach
    void effacer() {
        fil.shutdownNow();
        for (String sql : List.of("delete from journal_action",
                "delete from notification where destinataire_id in (select id from utilisateur where email like "
                + "'%.notes@insta.example')",
                "delete from validation_notes",
                "delete from note",
                "delete from critere",
                "delete from grille_evaluation",
                "delete from planning where annee_id in " + ANNEE,
                "delete from creneau where periode_id in (select id from periode_soutenance where annee_id in "
                        + ANNEE + ")",
                "delete from periode_soutenance where annee_id in " + ANNEE,
                "delete from salle where nom like 'Salle d''essai %'",
                "delete from projet where groupe_id in (select id from groupe where annee_id in " + ANNEE + ")",
                "delete from membre_groupe where groupe_id in (select id from groupe where annee_id in " + ANNEE + ")",
                "delete from groupe where annee_id in " + ANNEE,
                "delete from sujet_filiere where sujet_id in (select id from sujet where annee_id in " + ANNEE + ")",
                "delete from sujet_technologie where sujet_id in (select id from sujet where annee_id in " + ANNEE
                        + ")",
                "delete from sujet where annee_id in " + ANNEE,
                "delete from filiere where code = 'NOTC'",
                "delete from departement where code = 'NOTC'",
                "delete from annee_universitaire where libelle = '2095-2096'",
                "delete from utilisateur where email like '%.notes@insta.example'")) {
            jdbc.update(sql);
        }
    }

    @Test
    void laNotePasseDAbordLaGrilleNeSeModifiePlus() throws Exception {
        assertThat(enMemeTemps(() -> noter("12"), this::modifierLaGrille)).contains("Le jury a commencé à noter");
        assertThat(jdbc.queryForList("select libelle from critere", String.class)).containsExactly("Rapport");
        assertThat(valeurs()).containsExactly(12.0);
    }

    @Test
    void laGrillePasseDAbordLeJureDoitRecharger() throws Exception {
        assertThat(enMemeTemps(this::modifierLaGrille, () -> noter("12"))).contains("a été modifiée");
        assertThat(jdbc.queryForList("select libelle from critere", String.class)).containsExactly("Oral");
        assertThat(valeurs()).isEmpty();
    }

    @Test
    void deuxFenetresDuMemeJureEnregistrentEnMemeTemps() throws Exception {
        assertThat(enMemeTemps(() -> noter("12"), () -> noter("8"))).contains("a changé dans une autre fenêtre");
        assertThat(valeurs()).containsExactly(12.0);
    }

    /** La note passe d'abord : la validation porte sur un affichage dépassé, elle est refusée. */
    @Test
    void laNotePasseDAbordLaValidationEstRefusee() throws Exception {
        noter("12");
        assertThat(enMemeTemps(() -> noter("8", "12"), () -> valider(1))).contains("Une note a changé");
        assertThat(valeurs()).containsExactly(8.0);
        assertThat(notesFinales()).isEmpty();
    }

    @Test
    void laValidationPasseDAbordLaSaisieEstRefusee() throws Exception {
        noter("12");
        assertThat(enMemeTemps(() -> valider(1), () -> noter("8", "12"))).contains("ont été validées le");
        assertThat(valeurs()).containsExactly(12.0);
        assertThat(notesFinales()).containsExactly(12.0);
    }

    @Test
    void deuxValidationsEnMemeTempsNEnGardentQuUne() throws Exception {
        noter("12");
        assertThat(enMemeTemps(() -> valider(1), () -> valider(1))).contains("déjà validées");
        assertThat(notesFinales()).containsExactly(12.0);
    }

    @Test
    void deuxAnnulationsEnMemeTempsNEnGardentQuUne() throws Exception {
        noter("12");
        valider(1);
        Long id = jdbc.queryForObject("select id from validation_notes", Long.class);
        assertThat(enMemeTemps(() -> annuler(id, "Premier motif fictif"), () -> annuler(id, "Second motif fictif")))
                .contains("déjà été annulée");
        assertThat(jdbc.queryForList("select motif from validation_notes", String.class))
                .containsExactly("Premier motif fictif");
    }

    /** L'annulation passe d'abord : la saisie, qui attendait, est acceptée. */
    @Test
    void lAnnulationPasseDAbordLaSaisieRouvre() throws Exception {
        noter("12");
        valider(1);
        Long id = jdbc.queryForObject("select id from validation_notes", Long.class);
        assertThat(enMemeTemps(() -> annuler(id, "Erreur de saisie fictive"), () -> noter("8", "12")))
                .isEqualTo("accepté");
        assertThat(valeurs()).containsExactly(8.0);
        assertThat(jdbc.queryForObject("select version_notes from soutenance where id = ?", Long.class, soutenance))
                .isEqualTo(2);
    }

    @Test
    void laPublicationPasseDAbordLAnnulationEstRefusee() throws Exception {
        Long id = notesValidees();
        String liste = publications.apercu(admin, filiere).liste();
        assertThat(enMemeTemps(() -> publier(liste), () -> annuler(id, "Motif fictif assez long")))
                .contains("ne s'annule plus");
        // L'e-mail part après la validation et échoue (serveur injoignable) : la publication reste.
        assertThat(publiees()).isOne();
    }

    @Test
    void lAnnulationPasseDAbordRienNEstPublie() throws Exception {
        Long id = notesValidees();
        String liste = publications.apercu(admin, filiere).liste();
        assertThat(enMemeTemps(() -> annuler(id, "Motif fictif assez long"), () -> publier(liste)))
                .contains("a changé depuis votre affichage");
        assertThat(publiees()).isZero();
        assertThat(notifications()).isZero();
    }

    @Test
    void deuxPublicationsEnMemeTempsNePreviennentQuUneFois() throws Exception {
        notesValidees();
        String liste = publications.apercu(admin, filiere).liste();
        assertThat(enMemeTemps(() -> publier(liste), () -> publier(liste))).contains("a changé depuis votre");
        assertThat(publiees()).isOne();
        assertThat(notifications()).isOne();
    }

    /** US-55 : si la ligne du journal ne peut pas s'écrire, les notes ne sont pas enregistrées non plus. */
    @Test
    void sansSaLigneDeJournalLActionEstAnnulee() {
        jdbc.execute("alter table journal_action add constraint ck_panne check (action <> 'NOTES_MODIFIEES')");
        try {
            assertThatThrownBy(() -> noter("12")).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("alter table journal_action drop constraint ck_panne");
        }
        assertThat(valeurs()).isEmpty();
        assertThat(lignesDuJournal()).isEmpty();
    }

    /** Dans l'autre sens : l'action annulée à la fin emporte sa ligne. */
    @Test
    void lActionAnnuleeEmporteSaLigneDeJournal() {
        transaction.executeWithoutResult(t -> {
            noter("12");
            assertThat(lignesDuJournal()).containsExactly("NOTES_MODIFIEES");
            t.setRollbackOnly();
        });
        assertThat(valeurs()).isEmpty();
        assertThat(lignesDuJournal()).isEmpty();
    }

    /** Deux demandes simultanées, une seule acceptée : une seule ligne. */
    @Test
    void uneActionRefuseeNEcritRienDansLeJournal() throws Exception {
        noter("12");
        assertThat(enMemeTemps(() -> valider(1), () -> valider(1))).contains("déjà validées");
        assertThat(lignesDuJournal()).containsExactly("NOTES_MODIFIEES", "NOTES_VALIDEES");
    }

    private List<String> lignesDuJournal() {
        return jdbc.queryForList("select action from journal_action order by id", String.class);
    }

    private Long notesValidees() {
        noter("12");
        valider(1);
        return jdbc.queryForObject("select id from validation_notes", Long.class);
    }

    private void publier(String liste) {
        publications.publier(admin, filiere, new DemandePublication(liste));
    }

    private Long publiees() {
        return jdbc.queryForObject("select count(*) from validation_notes where publiee_le is not null", Long.class);
    }

    private Long notifications() {
        return jdbc.queryForObject("select count(*) from notification where titre like 'Résultat de votre%'",
                Long.class);
    }

    /** Le premier agit sans valider ; le second démarre alors, puis le premier valide. Rend le refus du second. */
    private String enMemeTemps(Runnable premier, Runnable second) throws Exception {
        CountDownLatch demarre = new CountDownLatch(1);
        Future<String> refus = transaction.execute(t -> {
            premier.run();
            Future<String> f = fil.submit(() -> {
                demarre.countDown();
                try {
                    second.run();
                    return "accepté";
                } catch (ResponseStatusException e) {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    return e.getReason();
                }
            });
            attendreLeVerrou(demarre, f);
            return f;
        });
        return refus.get(10, TimeUnit.SECONDS);
    }

    private static void attendreLeVerrou(CountDownLatch demarre, Future<String> second) {
        try {
            assertThat(demarre.await(5, TimeUnit.SECONDS)).isTrue();
            // Le temps qu'il se heurte à la ligne verrouillée par le premier.
            TimeUnit.MILLISECONDS.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThat(second.isDone()).as("le second attend le premier").isFalse();
    }

    private void noter(String valeur) {
        noter(valeur, null);
    }

    private void noter(String valeur, String precedente) {
        notes.enregistrer(jure, soutenance, new DemandeNotes(0L, List.of(new DemandeNote(critere,
                new BigDecimal(valeur), precedente == null ? null : new BigDecimal(precedente)))));
    }

    private void valider(long versionNotes) {
        validations.valider(admin, soutenance, new DemandeValidation(versionNotes));
    }

    private void annuler(Long id, String motif) {
        validations.annuler(admin, soutenance, new DemandeAnnulation(id, motif));
    }

    private List<Double> notesFinales() {
        return jdbc.queryForList("select note_finale from validation_notes", Double.class);
    }

    private void modifierLaGrille() {
        grilles.enregistrer(admin, filiere, new DemandeGrille(0L,
                List.of(new DemandeCritere(null, "Oral", BigDecimal.valueOf(100)))));
    }

    private List<Double> valeurs() {
        return jdbc.queryForList("select valeur from note", Double.class);
    }

    private Utilisateur compte(String prenom, Role role) {
        return garder(new Utilisateur("Essai", prenom, prenom + ".notes@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
