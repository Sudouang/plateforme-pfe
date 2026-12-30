package td.insta.pfe.reprise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.affectation.AffectationService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.reprise.RepriseDtos.DemandeReprise;
import td.insta.pfe.soutenance.PlanningsEssai;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.CalendrierVoeux;
import td.insta.pfe.voeu.VoeuxDtos.DemandeVoeux;
import td.insta.pfe.voeu.VoeuxService;

/**
 * US-80 : deux reprises du même projet en même temps, et une reprise pendant le lancement de
 * l'affectation, sur des transactions réellement validées. Les données sont effacées après chaque test.
 */
@SpringBootTest
class RepriseConcurrenteTest {

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private RepriseService reprises;

    @Autowired
    private ReinscriptionService reinscriptions;

    @Autowired
    private AffectationService affectations;

    @Autowired
    private VoeuxService voeux;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private JavaMailSender serveur;

    private long admin;
    private long etudiant;
    private long filiere;
    private long ancien;
    private long stock;

    @BeforeEach
    void preparer() {
        assertThat(jdbc.queryForObject("select count(*) from annee_universitaire where active", Long.class)).isZero();
        transaction.executeWithoutResult(t -> {
            Utilisateur a = compte("Admin", Role.ADMINISTRATEUR);
            Utilisateur encadrant = compte("Idriss", Role.ENSEIGNANT);
            Utilisateur e = compte("Hawa", Role.ETUDIANT);
            Departement d = persister(new Departement("REPR", "Département d'essai"));
            Filiere f = persister(new Filiere("REPR", "Filière d'essai", Niveau.LICENCE, d, null));
            persister(new ProfilEtudiant(e, "REPR-001", f));
            LocalDate debut = Fuseau.aujourdhui().minusDays(30);
            AnneeUniversitaire passee = persister(new AnneeUniversitaire("2096-2097", debut.minusDays(400),
                    debut.minusDays(100)));
            AnneeUniversitaire active = persister(new AnneeUniversitaire("2097-2098", debut, debut.plusDays(300)));
            em.flush();
            jdbc.update("update annee_universitaire set active = true where libelle = '2097-2098'");
            em.refresh(active);
            ancien = persister(new Projet(persister(new Groupe(passee, f, e)), sujet("Capteurs", encadrant, passee, f,
                    a))).getId();
            stock = sujet("Stock", encadrant, active, f, a).getId();
            persister(new CalendrierVoeux(f, active, Fuseau.aujourdhui().plusDays(5), a));
            persister(new MoyenneEtudiant(e.getId(), active.getId(), new BigDecimal("12.00"), a));
            admin = a.getId();
            etudiant = e.getId();
            filiere = f.getId();
        });
    }

    @AfterEach
    void effacer() {
        String annees = "(select id from annee_universitaire where libelle in ('2096-2097', '2097-2098'))";
        String groupes = "(select id from groupe where annee_id in " + annees + ")";
        String sujets = "(select id from sujet where annee_id in " + annees + ")";
        String soutenances = "(select id from soutenance where projet_id in (select id from projet where groupe_id in "
                + groupes + "))";
        String periodes = "(select id from periode_soutenance where annee_id in " + annees + ")";
        String utilisateurs = "(select id from utilisateur where email like '%.reprise@insta.example')";
        for (String sql : List.of(
                "delete from journal_action where annee_id in " + annees,
                "delete from notification where destinataire_id in " + utilisateurs,
                "delete from affectation where groupe_id in " + groupes,
                "delete from campagne_affectation where annee_id in " + annees,
                "delete from voeu where sujet_id in " + sujets,
                "delete from liste_voeux where groupe_id in " + groupes,
                "delete from calendrier_voeux where annee_id in " + annees,
                "delete from moyenne_etudiant where annee_id in " + annees,
                "delete from validation_notes where soutenance_id in " + soutenances,
                "delete from membre_jury where soutenance_id in " + soutenances,
                "delete from soutenance where id in " + soutenances,
                "delete from planning where annee_id in " + annees,
                "delete from creneau where periode_id in " + periodes,
                "delete from periode_soutenance where annee_id in " + annees,
                "delete from salle where nom like 'Salle d''essai %'",
                "delete from projet where projet_origine_id is not null",
                "delete from projet where groupe_id in " + groupes,
                "delete from membre_groupe where groupe_id in " + groupes,
                "delete from groupe where annee_id in " + annees,
                "delete from sujet_filiere where sujet_id in " + sujets,
                "delete from sujet_technologie where sujet_id in " + sujets,
                "delete from sujet where annee_id in " + annees,
                "delete from profil_etudiant where utilisateur_id in " + utilisateurs,
                "delete from filiere where code = 'REPR'",
                "delete from departement where code = 'REPR'",
                "delete from annee_universitaire where libelle in ('2096-2097', '2097-2098')",
                "delete from utilisateur where email like '%.reprise@insta.example'")) {
            jdbc.update(sql);
        }
    }

    @RepeatedTest(3)
    void deuxReprisesSimultaneesNeCreentQuUnProjet() throws Exception {
        CountDownLatch depart = new CountDownLatch(1);
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            List<Future<String>> issues = List.of(fils.submit(essai(depart, this::reprendre)),
                    fils.submit(essai(depart, this::reprendre)));
            depart.countDown();
            List<String> recues = List.of(issues.get(0).get(30, TimeUnit.SECONDS),
                    issues.get(1).get(30, TimeUnit.SECONDS));
            assertThat(recues).containsExactlyInAnyOrder("ok", "Hawa Essai a déjà repris ce projet.");
        }
        assertThat(jdbc.queryForObject("select count(*) from projet where projet_origine_id = ?", Long.class, ancien))
                .isOne();
        assertThat(jdbc.queryForObject("select count(*) from journal_action where action = 'PROJET_REPRIS'",
                Long.class)).isOne();
    }

    @RepeatedTest(2)
    void deuxReinscriptionsSimultaneesNeCreentQuUnGroupe() throws Exception {
        jdbc.update("delete from projet where id = ?", ancien);
        long soutenu = soutenu();
        assertThat(soutenu).isPositive();
        CountDownLatch depart = new CountDownLatch(1);
        Callable<Object> reinscrire = () -> {
            reinscriptions.reinscrire(admin, etudiant);
            return null;
        };
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            List<Future<String>> issues = List.of(fils.submit(essai(depart, reinscrire)),
                    fils.submit(essai(depart, reinscrire)));
            depart.countDown();
            assertThat(List.of(issues.get(0).get(30, TimeUnit.SECONDS), issues.get(1).get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("ok", "Hawa Essai est déjà dans les listes de cette année.");
        }
        assertThat(jdbc.queryForObject("select count(*) from membre_groupe where etudiant_id = ? and annee_id ="
                + " (select id from annee_universitaire where active)", Long.class, etudiant)).isOne();
    }

    /** Un autre projet de l'année passée, avec des résultats publiés. */
    private long soutenu() {
        return transaction.execute(t -> {
            Groupe g = em.createQuery("select m.groupe from MembreGroupe m where m.etudiant.id = :e", Groupe.class)
                    .setParameter("e", etudiant).getSingleResult();
            Utilisateur a = em.find(Utilisateur.class, admin);
            Sujet s = em.createQuery("select s from Sujet s where s.titre = 'Capteurs'"
                    + " and s.annee.libelle = '2096-2097'", Sujet.class).getSingleResult();
            Projet p = persister(new Projet(g, s));
            PlanningsEssai.uneSoutenance(em, g.getFiliere(), g.getAnnee(), p, a, true);
            em.flush();
            jdbc.update("insert into validation_notes (soutenance_id, note_finale, validee_le, validee_par_id, active,"
                    + " publiee_le, publiee_par_id) values ((select id from soutenance where projet_id = ?), 8,"
                    + " current_timestamp, ?, true, current_timestamp, ?)", p.getId(), admin, admin);
            return p.getId();
        });
    }

    /** Le lancement tient l'année : la reprise l'attend, puis trouve l'étudiant dans le résultat. */
    @Test
    void uneReprisePendantLeLancementDeLAffectationAttendPuisEstRefusee() throws Exception {
        voeux.enregistrer(etudiant, new DemandeVoeux(null, List.of(stock)));
        jdbc.update("update calendrier_voeux set date_limite = ? where filiere_id = ?",
                Fuseau.aujourdhui().minusDays(1), filiere);
        CountDownLatch lance = new CountDownLatch(1);
        CountDownLatch valider = new CountDownLatch(1);
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            Future<?> lancement = fils.submit(() -> transaction.executeWithoutResult(t -> {
                affectations.lancer(admin, filiere);
                lance.countDown();
                attendre(valider);
            }));
            attendre(lance);
            Future<String> reprise = fils.submit(essai(lance, () -> reprendre("PERTES:" + etudiant + ":1::0")));
            assertThatThrownBy(() -> reprise.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            valider.countDown();
            lancement.get(30, TimeUnit.SECONDS);
            assertThat(reprise.get(30, TimeUnit.SECONDS)).contains("résultat de l'affectation de REPR");
        }
        assertThat(jdbc.queryForObject("select count(*) from projet where projet_origine_id = ?", Long.class, ancien))
                .isZero();
    }

    private Object reprendre(String... confirmations) {
        return reprises.reprendre(admin, ancien, new DemandeReprise(Set.of(etudiant), null, Set.of(confirmations)));
    }

    /** « ok », ou le message du refus 409. */
    private static Callable<String> essai(CountDownLatch depart, Callable<?> action) {
        return () -> {
            attendre(depart);
            try {
                action.call();
                return "ok";
            } catch (ResponseStatusException e) {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                return e.getReason();
            }
        };
    }

    private static void attendre(CountDownLatch signal) {
        try {
            assertThat(signal.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private Sujet sujet(String titre, Utilisateur auteur, AnneeUniversitaire annee, Filiere f, Utilisateur decideur) {
        Sujet s = new Sujet(auteur, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 1, List.of(f), List.of("Linux")));
        s.soumettre();
        s.valider(decideur);
        return persister(s);
    }

    private Utilisateur compte(String prenom, Role role) {
        return persister(new Utilisateur("Essai", prenom, prenom.toLowerCase() + ".reprise@insta.example", "x", role));
    }

    private <T> T persister(T entite) {
        em.persist(entite);
        return entite;
    }
}
