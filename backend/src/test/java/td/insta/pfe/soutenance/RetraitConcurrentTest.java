package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.longThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.ConvocationsDtos.DemandeConvocations;
import td.insta.pfe.soutenance.RetraitDtos.DemandeRetrait;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-79 : le retrait et l'envoi des convocations, demandés en même temps sur des transactions
 * réellement validées. Sans transaction de test : les données sont effacées après chaque test.
 * Le fil des convocations ne démarre pas ({@code lancer} neutralisé) : un envoi validé reste donc
 * « en cours », comme pendant un vrai envoi.
 */
@SpringBootTest
class RetraitConcurrentTest {

    private static final String MOTIF = "Président du jury malade le jour prévu";

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private ConvocationService convocations;

    @Autowired
    private RetraitPublicationService retraits;

    @Autowired
    private EnvoisEnCours enCours;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private JavaMailSender serveur;

    @MockitoSpyBean
    private ExpediteurConvocations expediteur;

    @MockitoSpyBean
    private EnvoisFiliere envoisFiliere;

    private long admin;
    private long planning;

    @BeforeEach
    void preparer() {
        assertThat(jdbc.queryForObject("select count(*) from annee_universitaire where active", Long.class)).isZero();
        doNothing().when(expediteur).lancer(anyLong());
        transaction.executeWithoutResult(t -> {
            Utilisateur a = persister(new Utilisateur("Admin", "Concurrence", "admin.concurrence@insta.example", "x",
                    Role.ADMINISTRATEUR));
            Utilisateur encadrant = persister(new Utilisateur("Saleh", "Idriss", "idriss.concurrence@insta.example",
                    "x", Role.ENSEIGNANT));
            Utilisateur etudiant = persister(new Utilisateur("Ahmat", "Hawa", "hawa.concurrence@insta.example", "x",
                    Role.ETUDIANT));
            Departement d = persister(new Departement("CONC", "Département d'essai"));
            Filiere f = persister(new Filiere("CONC", "Filière d'essai", Niveau.LICENCE, d, null));
            LocalDate debut = Fuseau.aujourdhui().plusDays(30);
            AnneeUniversitaire annee = persister(new AnneeUniversitaire("2091-2092", debut, debut.plusDays(300)));
            jdbc.update("update annee_universitaire set active = true where libelle = '2091-2092'");
            em.flush();
            em.refresh(annee);
            Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu("Sujet d'essai", "Une description",
                    "Des objectifs", null, "Réseaux", 1, List.of(f), List.of("Linux")));
            s.soumettre();
            s.valider(a);
            Projet projet = persister(new Projet(persister(new Groupe(annee, f, etudiant)), persister(s)));
            PlanningsEssai.uneSoutenance(em, f, annee, projet, a, true);
            admin = a.getId();
        });
        planning = jdbc.queryForObject("select p.id from planning p join filiere f on f.id = p.filiere_id "
                + "where f.code = 'CONC'", Long.class);
    }

    @AfterEach
    void effacer() {
        jdbc.queryForList("select id from envoi_convocations", Long.class).forEach(enCours::retirer);
        String utilisateurs = "(select id from utilisateur where email like '%.concurrence@insta.example')";
        String soutenances = "(select id from soutenance where planning_id = " + planning + ")";
        String annee = "(select id from annee_universitaire where libelle = '2091-2092')";
        String projets = "(select p.id from projet p join sujet s on s.id = p.sujet_id where s.annee_id in " + annee
                + ")";
        for (String sql : List.of(
                "delete from notification where destinataire_id in " + utilisateurs,
                "delete from convocation where envoi_id in (select id from envoi_convocations where planning_id = "
                        + planning + ")",
                "delete from envoi_convocations where planning_id = " + planning,
                "delete from retrait_publication where planning_id = " + planning,
                "delete from membre_jury where soutenance_id in " + soutenances,
                "delete from soutenance where planning_id = " + planning,
                "delete from planning where id = " + planning,
                "delete from creneau where periode_id in (select id from periode_soutenance where annee_id in "
                        + annee + ")",
                "delete from periode_soutenance where annee_id in " + annee,
                "delete from salle where nom like 'Salle d''essai %'",
                "delete from projet where id in " + projets,
                "delete from membre_groupe where groupe_id in (select id from groupe where annee_id in " + annee + ")",
                "delete from groupe where annee_id in " + annee,
                "delete from sujet_filiere where sujet_id in (select id from sujet where annee_id in " + annee + ")",
                "delete from sujet_technologie where sujet_id in (select id from sujet where annee_id in " + annee
                        + ")",
                "delete from sujet where annee_id in " + annee,
                "delete from filiere where code = 'CONC'",
                "delete from departement where code = 'CONC'",
                "delete from annee_universitaire where libelle = '2091-2092'",
                "delete from utilisateur where email like '%.concurrence@insta.example'")) {
            jdbc.update(sql);
        }
        assertThat(jdbc.queryForObject("select count(*) from utilisateur where email like '%.concurrence@%'",
                Long.class)).isZero();
    }

    @RepeatedTest(3)
    void unEnvoiEtUnRetraitSimultanesUnSeulPasseEtLAutreRecoitUn409Lisible() throws Exception {
        long version = jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService fils = Executors.newFixedThreadPool(2);
        List<Future<String>> resultats = new ArrayList<>();
        try {
            resultats.add(fils.submit(essai(depart, () -> convocations.envoyer(admin, planning,
                    new DemandeConvocations(version)))));
            resultats.add(fils.submit(essai(depart, () -> retraits.retirer(admin, planning,
                    new DemandeRetrait(version, MOTIF)))));
            depart.countDown();
            List<String> issues = new ArrayList<>();
            for (Future<String> r : resultats) {
                issues.add(r.get(30, TimeUnit.SECONDS));
            }
            assertThat(issues).filteredOn("ok"::equals).hasSize(1);
            String refus = issues.stream().filter(i -> !"ok".equals(i)).findFirst().orElseThrow();
            assertThat(refus).isIn(
                    // Le retrait est passé : le planning n'est plus publié.
                    "Les convocations ne partent que d'un planning publié : publiez d'abord le planning de CONC.",
                    // L'envoi est passé : il est en cours.
                    "L'envoi des convocations de CONC est en cours : attendez qu'il se termine pour retirer la "
                            + "publication.");
        } finally {
            fils.shutdownNow();
        }
        long publie = jdbc.queryForObject("select count(*) from planning where id = ? and publie_le is not null",
                Long.class, planning);
        long envois = jdbc.queryForObject("select count(*) from envoi_convocations where planning_id = ?", Long.class,
                planning);
        // Soit l'envoi est parti d'un planning resté publié, soit le planning est revenu au brouillon sans envoi.
        assertThat(publie).isEqualTo(envois);
    }

    /**
     * L'ordre inverse, rendu certain : le retrait tient la ligne du planning quand l'envoi arrive.
     * L'envoi attend la fin du retrait, puis trouve un planning qui n'est plus publié.
     */
    @Test
    void unEnvoiQuiArrivePendantLeRetraitAttendPuisEstRefuse() throws Exception {
        long version = jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
        CountDownLatch verrouPris = new CountDownLatch(1);
        doAnswer(appel -> {
            verrouPris.countDown();
            Thread.sleep(300);
            return appel.callRealMethod();
        }).when(envoisFiliere).enCours(anyLong(), anyLong());
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService fils = Executors.newFixedThreadPool(2);
        try {
            Future<String> retrait = fils.submit(essai(depart, () -> retraits.retirer(admin, planning,
                    new DemandeRetrait(version, MOTIF))));
            depart.countDown();
            assertThat(verrouPris.await(30, TimeUnit.SECONDS)).isTrue();
            Future<String> envoi = fils.submit(essai(new CountDownLatch(0), () -> convocations.envoyer(admin,
                    planning, new DemandeConvocations(version))));
            assertThat(retrait.get(30, TimeUnit.SECONDS)).isEqualTo("ok");
            assertThat(envoi.get(30, TimeUnit.SECONDS)).isEqualTo(
                    "Les convocations ne partent que d'un planning publié : publiez d'abord le planning de CONC.");
        } finally {
            fils.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations where planning_id = ?", Long.class,
                planning)).isZero();
    }

    @Test
    void unRetraitDontLaTransactionEstAnnuleeNEnvoieAucunAvis() {
        long version = jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);
        transaction.executeWithoutResult(t -> convocations.envoyer(admin, planning, new DemandeConvocations(version)));
        long envoi = jdbc.queryForObject("select id from envoi_convocations where planning_id = ?", Long.class,
                planning);
        // L'envoi est terminé : ses lignes sont acceptées, la personne a bien été convoquée.
        jdbc.update("update convocation set statut = 'ACCEPTEE' where envoi_id = ?", envoi);
        enCours.retirer(envoi);
        long versionPubliee = jdbc.queryForObject("select version from planning where id = ?", Long.class, planning);

        transaction.executeWithoutResult(t -> {
            retraits.retirer(admin, planning, new DemandeRetrait(versionPubliee, MOTIF));
            long avis = jdbc.queryForObject("select id from envoi_convocations where nature = 'RETRAIT' and "
                    + "planning_id = ?", Long.class, planning);
            assertThat(enCours.contient(avis)).isTrue();
            t.setRollbackOnly();
        });

        // Seul l'envoi des convocations a été lancé, jamais l'avis de retrait.
        verify(expediteur).lancer(envoi);
        verify(expediteur, never()).lancer(longThat(id -> id != envoi));
        verify(serveur, after(300).never()).send(any(SimpleMailMessage.class));
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations where nature = 'RETRAIT'",
                Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from retrait_publication", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select publie_le is not null from planning where id = ?", Boolean.class,
                planning)).isTrue();
        assertThat(enCours.contient(envoi)).isFalse();
    }

    /** Attend le départ, appelle le service et rend « ok » ou le texte du refus 409. */
    private static Callable<String> essai(CountDownLatch depart, Runnable appel) {
        return () -> {
            depart.await();
            try {
                appel.run();
                return "ok";
            } catch (ResponseStatusException e) {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                return e.getReason();
            }
        };
    }

    private <T> T persister(T entite) {
        em.persist(entite);
        return entite;
    }
}
