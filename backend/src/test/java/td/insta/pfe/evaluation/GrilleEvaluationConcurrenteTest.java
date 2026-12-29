package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeCritere;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeGrille;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.GrilleFiliere;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-49 : deux enregistrements de la même grille en même temps, sur des transactions réellement
 * validées. Le second lit l'état d'avant, attend la fin du premier, puis reçoit un 409 qui explique
 * quoi faire. Sans transaction de test : les données sont effacées après chaque test.
 */
@SpringBootTest
class GrilleEvaluationConcurrenteTest {

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private GrilleEvaluationService service;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    private final ExecutorService fil = Executors.newSingleThreadExecutor();
    private Long admin;
    private Long filiere;

    @BeforeEach
    void preparer() {
        transaction.executeWithoutResult(t -> {
            Utilisateur a = new Utilisateur("Admin", "Grille", "admin.grille@insta.example", "x", Role.ADMINISTRATEUR);
            Departement d = new Departement("GRIL", "Département d'essai");
            Filiere f = new Filiere("GRIL", "Filière d'essai", Niveau.LICENCE, d, null);
            LocalDate debut = Fuseau.aujourdhui().minusDays(30);
            List.of(a, d, f, new AnneeUniversitaire("2093-2094", debut, debut.plusDays(300))).forEach(em::persist);
            em.flush();
            jdbc.update("update annee_universitaire set active = true where libelle = '2093-2094'");
            admin = a.getId();
            filiere = f.getId();
        });
    }

    @AfterEach
    void effacer() {
        fil.shutdownNow();
        jdbc.update("delete from critere");
        jdbc.update("delete from grille_evaluation");
        jdbc.update("delete from annee_universitaire where libelle = '2093-2094'");
        jdbc.update("delete from filiere where code = 'GRIL'");
        jdbc.update("delete from departement where code = 'GRIL'");
        jdbc.update("delete from utilisateur where email = 'admin.grille@insta.example'");
    }

    @Test
    void deuxPremiersEnregistrementsSimultanes() throws Exception {
        assertThat(enMemeTemps(null)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(libelles()).containsExactly("Premier");
    }

    @Test
    void deuxModificationsSimultanees() throws Exception {
        GrilleFiliere g = service.enregistrer(admin, filiere, demande(null, "Départ"));
        assertThat(enMemeTemps(g.version())).isEqualTo(HttpStatus.CONFLICT);
        assertThat(libelles()).containsExactly("Premier");
    }

    /** Le premier enregistre sans valider ; le second démarre alors, puis le premier valide. */
    private HttpStatus enMemeTemps(Long version) throws Exception {
        CountDownLatch demarre = new CountDownLatch(1);
        Future<HttpStatus> second = transaction.execute(t -> {
            service.enregistrer(admin, filiere, demande(version, "Premier"));
            Future<HttpStatus> f = fil.submit(() -> {
                demarre.countDown();
                try {
                    service.enregistrer(admin, filiere, demande(version, "Second"));
                    return HttpStatus.OK;
                } catch (ResponseStatusException e) {
                    assertThat(e.getReason()).contains("La grille de GRIL vient d'être enregistrée");
                    return HttpStatus.valueOf(e.getStatusCode().value());
                }
            });
            attendreLeVerrou(demarre, f);
            return f;
        });
        return second.get(10, TimeUnit.SECONDS);
    }

    private static void attendreLeVerrou(CountDownLatch demarre, Future<HttpStatus> second) {
        try {
            assertThat(demarre.await(5, TimeUnit.SECONDS)).isTrue();
            // Le temps qu'il lise l'état d'avant et se heurte à la ligne verrouillée par le premier.
            TimeUnit.MILLISECONDS.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        assertThat(second.isDone()).as("le second attend le premier").isFalse();
    }

    private List<String> libelles() {
        return jdbc.queryForList("select libelle from critere", String.class);
    }

    private static DemandeGrille demande(Long version, String libelle) {
        return new DemandeGrille(version, List.of(new DemandeCritere(null, libelle, BigDecimal.valueOf(100))));
    }
}
