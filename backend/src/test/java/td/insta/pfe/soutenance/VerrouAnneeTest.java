package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.affectation.AffectationDtos.DemandeAjustement;
import td.insta.pfe.affectation.PublicationService;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** US-54 : le verrou de l'année ne se bloque ni avec celui du planning, ni avec un changement d'année active. */
@SpringBootTest
class VerrouAnneeTest {

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private GardeAnnee garde;

    @Autowired
    private VerrouPublication verrou;

    @Autowired
    private PublicationService affectations;

    @Autowired
    private AnneeService annees;

    private final ExecutorService fils = Executors.newFixedThreadPool(2);
    private Long admin;
    private Long filiere;
    private Long premiere;
    private Long seconde;

    @BeforeEach
    void preparer() {
        transaction.executeWithoutResult(t -> {
            admin = garder(new Utilisateur("Essai", "Admin", "admin.verrou@insta.example", "x", Role.ADMINISTRATEUR))
                    .getId();
            Departement d = garder(new Departement("VERR", "Département d'essai"));
            filiere = garder(new Filiere("VERR", "Filière d'essai", Niveau.LICENCE, d, null)).getId();
            premiere = garder(new AnneeUniversitaire("2083-2084", LocalDate.of(2083, 10, 1),
                    LocalDate.of(2084, 7, 31))).getId();
            seconde = garder(new AnneeUniversitaire("2084-2085", LocalDate.of(2084, 10, 1),
                    LocalDate.of(2085, 7, 31))).getId();
        });
        jdbc.update("update annee_universitaire set active = true where id = ?", premiere);
    }

    @AfterEach
    void effacer() {
        fils.shutdownNow();
        for (String sql : List.of("delete from annee_universitaire where libelle in ('2083-2084', '2084-2085')",
                "delete from filiere where code = 'VERR'", "delete from departement where code = 'VERR'",
                "delete from utilisateur where email = 'admin.verrou@insta.example'")) {
            jdbc.update(sql);
        }
    }

    /**
     * Le planning se publie : il tient le verrou de publication, puis écrit dans l'année. Un changement
     * d'affectation arrivé entre les deux attend sans tenir l'année ; l'ordre inverse les bloquerait 2 s.
     */
    @Test
    void lAffectationAttendLaPublicationDuPlanningSansTenirLAnnee() throws Exception {
        CountDownLatch commencee = new CountDownLatch(1);
        CountDownLatch ecrire = new CountDownLatch(1);
        Future<Boolean> publication = fils.submit(() -> verrou.publier(() -> {
            commencee.countDown();
            attendre(ecrire);
            transaction.executeWithoutResult(t -> garde.exiger(premiere));
            return true;
        }));
        assertThat(commencee.await(5, TimeUnit.SECONDS)).isTrue();
        Future<String> ajustement = fils.submit(() -> {
            try {
                affectations.ajuster(admin, filiere, 1L, new DemandeAjustement(null, false, null));
                return "accepté";
            } catch (ResponseStatusException e) {
                return e.getReason();
            }
        });
        TimeUnit.MILLISECONDS.sleep(300);
        assertThat(ajustement.isDone()).isFalse();
        ecrire.countDown();

        assertThat(publication.get(1, TimeUnit.SECONDS)).isTrue();
        assertThat(ajustement.get(5, TimeUnit.SECONDS)).doesNotContain("en cours de publication");
    }

    /** Deux administrateurs changent d'année active en même temps, dans les deux sens. */
    @Test
    void deuxActivationsSimultaneesSAttendent() throws Exception {
        for (int i = 0; i < 10; i++) {
            Future<?> a = fils.submit(() -> annees.activer(premiere));
            Future<?> b = fils.submit(() -> annees.activer(seconde));
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("select count(*) from annee_universitaire where active", Long.class))
                    .isOne();
        }
    }

    private static void attendre(CountDownLatch signal) {
        try {
            signal.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
