package td.insta.pfe.annee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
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
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import td.insta.pfe.binome.Groupe;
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
 * US-54 : le contrôle central, au moment de l'écriture, sur H2 comme sur PostgreSQL. Les transactions sont
 * réellement validées ; les données sont effacées après chaque test.
 */
@SpringBootTest
class GardeAnneeTest {

    private static final String ANNEE = "(select id from annee_universitaire where libelle = '2093-2094')";

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private GardeAnnee garde;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    private final ExecutorService fil = Executors.newSingleThreadExecutor();
    private Long annee;
    private Long sujet;
    private Long filiere;
    private Long membreJury;

    @BeforeEach
    void preparer() {
        transaction.executeWithoutResult(t -> {
            Utilisateur a = compte("admin", Role.ADMINISTRATEUR);
            Utilisateur j = compte("jure", Role.ENSEIGNANT);
            Utilisateur e = compte("etudiant", Role.ETUDIANT);
            Departement d = garder(new Departement("GARD", "Département d'essai"));
            Filiere f = garder(new Filiere("GARD", "Filière d'essai", Niveau.LICENCE, d, null));
            filiere = garder(new Filiere("GARE", "Autre filière d'essai", Niveau.LICENCE, d, null)).getId();
            AnneeUniversitaire u = garder(new AnneeUniversitaire("2093-2094", LocalDate.of(2093, 10, 1),
                    LocalDate.of(2094, 7, 31)));
            Sujet s = garder(new Sujet(j, u, new Sujet.Contenu("Annuaire", "Une description", "Des objectifs", null,
                    "Réseaux", 2, List.of(f), List.of("Linux"))));
            Projet p = garder(new Projet(garder(new Groupe(u, f, e)), s));
            Long soutenance = PlanningsEssai.avecJury(em, f, u, p, a, Map.of(RoleJury.ENCADRANT, j), true);
            annee = u.getId();
            sujet = s.getId();
            membreJury = jdbc.queryForObject("select id from membre_jury where soutenance_id = ?", Long.class,
                    soutenance);
        });
    }

    @AfterEach
    void effacer() {
        fil.shutdownNow();
        for (String sql : List.of("delete from liste_jures where annee_id in " + ANNEE,
                "delete from planning where annee_id in " + ANNEE,
                "delete from creneau where periode_id in (select id from periode_soutenance where annee_id in "
                        + ANNEE + ")",
                "delete from periode_soutenance where annee_id in " + ANNEE,
                "delete from salle where nom like 'Salle d''essai %'",
                "delete from projet where groupe_id in (select id from groupe where annee_id in " + ANNEE + ")",
                "delete from groupe where annee_id in " + ANNEE,
                "delete from sujet where annee_id in " + ANNEE,
                "delete from filiere where code in ('GARD', 'GARE')",
                "delete from departement where code = 'GARD'",
                "delete from annee_universitaire where libelle = '2093-2094'",
                "delete from utilisateur where email like '%.garde@insta.example'")) {
            jdbc.update(sql);
        }
    }

    @Test
    void ecritTantQueLAnneeNEstPasArchivee() {
        assertThatCode(() -> modifierLeTitre("Annuaire LDAP")).doesNotThrowAnyException();
        assertThat(jdbc.queryForObject("select titre from sujet where id = ?", String.class, sujet))
                .isEqualTo("Annuaire LDAP");
    }

    @Test
    void refuseInsertionModificationEtSuppression() {
        archiver();
        refuse(() -> transaction.executeWithoutResult(t -> {
            Sujet s = em.find(Sujet.class, sujet);
            em.persist(new Sujet(s.getAuteur(), s.getAnnee(), new Sujet.Contenu("Autre", "Une description",
                    "Des objectifs", null, "Réseaux", 2, List.of(), List.of())));
        }));
        refuse(() -> modifierLeTitre("Autre titre"));
        refuse(() -> transaction.executeWithoutResult(t -> em.remove(em.find(Sujet.class, sujet))));
        assertThat(jdbc.queryForList("select titre from sujet where annee_id = ?", String.class, annee))
                .containsExactly("Annuaire");
    }

    /** Membre du jury → soutenance → planning → année : l'année se lit sans charger ces entités. */
    @Test
    void retrouveLAnneeAPlusieursNiveaux() {
        archiver();
        refuse(() -> transaction.executeWithoutResult(t -> em.remove(entite("MembreJury", membreJury))));
    }

    @Test
    void refuseUnChangementDansUneSeuleTableDeLiaison() {
        archiver();
        refuse(() -> transaction.executeWithoutResult(
                t -> liaison("filieres").add(em.getReference(Filiere.class, filiere))));
        refuse(() -> transaction.executeWithoutResult(t -> liaison("technologies").add("Java")));
        refuse(() -> transaction.executeWithoutResult(t -> liaison("technologies").clear()));
        assertThat(jdbc.queryForObject("select count(*) from sujet_filiere where sujet_id = ?", Long.class, sujet))
                .isEqualTo(1);
        assertThat(jdbc.queryForList("select technologie from sujet_technologie where sujet_id = ?", String.class,
                sujet)).containsExactly("Linux");
    }

    @Test
    void lesJuresAutorisesNeChangentPlus() {
        jdbc.update("insert into liste_jures (filiere_id, annee_id, auteur_id, date_modification, version) select "
                + filiere + ", " + annee + ", id, current_timestamp, 0 from utilisateur where email = "
                + "'admin.garde@insta.example'");
        Long liste = jdbc.queryForObject("select id from liste_jures where annee_id = ?", Long.class, annee);
        archiver();
        refuse(() -> transaction.executeWithoutResult(t -> liaison(entite("ListeJures", liste), "jures")
                .add(auteur())));
        assertThat(jdbc.queryForObject("select count(*) from jure_autorise where liste_id = ?", Long.class, liste))
                .isZero();
    }

    /** Une requête groupée échappe à Hibernate : le service appelle la garde lui-même. */
    @Test
    void uneRequeteGroupeeSeControleAvant() {
        assertThatCode(() -> transaction.executeWithoutResult(t -> garde.exiger(annee))).doesNotThrowAnyException();
        archiver();
        refuse(() -> transaction.executeWithoutResult(t -> garde.exiger(annee)));
    }

    /** Un long calcul lit sans écrire : il ne retient pas l'archivage. */
    @Test
    void uneLectureNePrendPasLeVerrou() {
        transaction.executeWithoutResult(t -> {
            assertThat(em.find(Sujet.class, sujet).getTitre()).isEqualTo("Annuaire");
            Future<?> archivage = fil.submit(this::archiver);
            assertThatCode(() -> archivage.get(5, TimeUnit.SECONDS)).doesNotThrowAnyException();
        });
    }

    @Test
    void uneAnneeArchiveeNeSeModifieEtNeSeSupprimePas() {
        archiver();
        refuse(() -> transaction.executeWithoutResult(t -> annees.findById(annee).orElseThrow()
                .modifier("2093-2094", LocalDate.of(2093, 9, 1), LocalDate.of(2094, 7, 31))));
        refuse(() -> transaction.executeWithoutResult(t -> annees.deleteById(annee)));
    }

    @Test
    void lArchivageAttendUneEcritureCommencee() throws Exception {
        CountDownLatch ecrit = new CountDownLatch(1);
        CountDownLatch finir = new CountDownLatch(1);
        Future<?> ecriture = fil.submit(() -> transaction.executeWithoutResult(t -> {
            em.find(Sujet.class, sujet).modifier(contenu("Écrit avant"));
            em.flush();
            ecrit.countDown();
            attendre(finir);
        }));
        assertThat(ecrit.await(10, TimeUnit.SECONDS)).isTrue();
        try (ExecutorService second = Executors.newSingleThreadExecutor()) {
            Future<Boolean> archivage = second.submit(() -> transaction.execute(t -> {
                AnneeUniversitaire a = annees.verrouiller(annee).orElseThrow();
                a.archiver(auteur(), Instant.now());
                return ecriture.isDone() || finir.getCount() == 0;
            }));
            Thread.sleep(300);
            assertThat(archivage.isDone()).isFalse();
            finir.countDown();
            assertThat(archivage.get(10, TimeUnit.SECONDS)).isTrue();
        }
        ecriture.get(10, TimeUnit.SECONDS);
        assertThat(jdbc.queryForObject("select titre from sujet where id = ?", String.class, sujet))
                .isEqualTo("Écrit avant");
    }

    @Test
    void uneEcritureArriveePendantLArchivageEstRefusee() throws Exception {
        CountDownLatch verrou = new CountDownLatch(1);
        CountDownLatch finir = new CountDownLatch(1);
        Future<?> archivage = fil.submit(() -> transaction.executeWithoutResult(t -> {
            annees.verrouiller(annee).orElseThrow().archiver(auteur(), Instant.now());
            em.flush();
            verrou.countDown();
            attendre(finir);
        }));
        assertThat(verrou.await(10, TimeUnit.SECONDS)).isTrue();
        try (ExecutorService second = Executors.newSingleThreadExecutor()) {
            Future<Throwable> ecriture = second.submit(() -> erreur(() -> modifierLeTitre("Trop tard")));
            Thread.sleep(300);
            assertThat(ecriture.isDone()).isFalse();
            finir.countDown();
            archivage.get(10, TimeUnit.SECONDS);
            assertThat(ecriture.get(10, TimeUnit.SECONDS)).hasRootCauseInstanceOf(AnneeArchiveeException.class);
        }
        assertThat(jdbc.queryForObject("select titre from sujet where id = ?", String.class, sujet))
                .isEqualTo("Annuaire");
    }

    /** Le verrou est partagé sur PostgreSQL seulement : H2, la base des tests, n'a que le verrou exclusif. */
    @Test
    void deuxEcrituresNeSAttendentPas() throws Exception {
        assumeTrue(Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) c -> c.getMetaData()
                .getDatabaseProductName().equals("PostgreSQL"))));
        CountDownLatch ecrit = new CountDownLatch(1);
        CountDownLatch finir = new CountDownLatch(1);
        Future<?> premiere = fil.submit(() -> transaction.executeWithoutResult(t -> {
            em.find(Sujet.class, sujet).modifier(contenu("Première"));
            em.flush();
            ecrit.countDown();
            attendre(finir);
        }));
        assertThat(ecrit.await(10, TimeUnit.SECONDS)).isTrue();
        try (ExecutorService second = Executors.newSingleThreadExecutor()) {
            second.submit(() -> transaction.executeWithoutResult(t -> em.remove(entite("MembreJury", membreJury)))).get(5, TimeUnit.SECONDS);
        } finally {
            finir.countDown();
        }
        premiere.get(10, TimeUnit.SECONDS);
    }

    private void modifierLeTitre(String titre) {
        transaction.executeWithoutResult(t -> em.find(Sujet.class, sujet).modifier(contenu(titre)));
    }

    private Sujet.Contenu contenu(String titre) {
        return new Sujet.Contenu(titre, "Une description", "Des objectifs", null, "Réseaux", 2,
                List.copyOf(em.find(Sujet.class, sujet).getFilieres()), List.of("Linux"));
    }

    private Collection<Object> liaison(String champ) {
        return liaison(em.find(Sujet.class, sujet), champ);
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> liaison(Object entite, String champ) {
        return (Collection<Object>) ReflectionTestUtils.getField(entite, champ);
    }

    /** Une entité que son paquet ne rend pas publique. */
    private Object entite(String nom, Long id) {
        return em.find(em.getMetamodel().getEntities().stream().filter(x -> x.getName().equals(nom)).findFirst()
                .orElseThrow().getJavaType(), id);
    }

    private void archiver() {
        transaction.executeWithoutResult(t -> annees.verrouiller(annee).orElseThrow().archiver(auteur(), Instant.now()));
    }

    private Utilisateur auteur() {
        return em.createQuery("select u from Utilisateur u where u.email = 'admin.garde@insta.example'",
                Utilisateur.class).getSingleResult();
    }

    private static void refuse(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).satisfiesAnyOf(
                e -> assertThat(e).isInstanceOf(AnneeArchiveeException.class),
                e -> assertThat(e).hasRootCauseInstanceOf(AnneeArchiveeException.class));
    }

    private static Throwable erreur(Runnable action) {
        try {
            action.run();
            return null;
        } catch (RuntimeException e) {
            return new IllegalStateException(e);
        }
    }

    private static void attendre(CountDownLatch signal) {
        try {
            signal.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Utilisateur compte(String prenom, Role role) {
        return garder(new Utilisateur("Essai", prenom, prenom + ".garde@insta.example", "x", role));
    }

    private <T> T garder(T entite) {
        em.persist(entite);
        return entite;
    }
}
