package td.insta.pfe.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.ImportSujetsService;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-55 : si le journal ne peut pas s'écrire, aucun sujet du fichier n'est importé. Sans transaction de
 * test, pour vérifier la vraie annulation ; les données sont donc effacées à la main.
 */
@SpringBootTest
class ImportSansJournalTest {

    private static final String ANNEE = "2094-2095";

    @Autowired
    private ImportSujetsService imports;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    private Long responsable;

    @BeforeEach
    void preparer() {
        transaction.executeWithoutResult(t -> {
            Utilisateur brahim = new Utilisateur("Oumar", "Brahim", "brahim.journal@insta.example", "x",
                    Role.RESPONSABLE);
            em.persist(brahim);
            Departement d = new Departement("JOUR", "Département d'essai");
            em.persist(d);
            em.persist(new Filiere("JOUR", "Filière d'essai", Niveau.LICENCE, d, brahim));
            LocalDate debut = Fuseau.aujourdhui().minusDays(30);
            em.persist(new AnneeUniversitaire(ANNEE, debut, debut.plusDays(300)));
            em.flush();
            jdbc.update("update annee_universitaire set active = true where libelle = ?", ANNEE);
            responsable = brahim.getId();
        });
        // La première ligne du journal passe, la seconde échoue.
        jdbc.execute("alter table journal_action add constraint ck_panne check (objet <> 'Capteurs')");
    }

    @AfterEach
    void effacer() {
        jdbc.execute("alter table journal_action drop constraint ck_panne");
        for (String sql : List.of("delete from filiere where code = 'JOUR'",
                "delete from departement where code = 'JOUR'",
                "delete from annee_universitaire where libelle = '" + ANNEE + "'",
                "delete from utilisateur where email = 'brahim.journal@insta.example'")) {
            jdbc.update(sql);
        }
    }

    @Test
    void siLeJournalEchoueAucunSujetNEstImporte() throws IOException {
        byte[] fichier = ClasseurSujets.de(sujet("Annuaire"), sujet("Capteurs"));
        assertThatThrownBy(() -> imports.importer(fichier, false, responsable))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(nombre("sujet where titre in ('Annuaire', 'Capteurs')")).isZero();
        assertThat(nombre("journal_action")).isZero();
        assertThat(nombre("notification where destinataire_id = " + responsable)).isZero();
    }

    private static String[] sujet(String titre) {
        return new String[] {titre, "brahim.journal@insta.example", "Réseaux", "1", "JOUR", "Une description",
                "Des objectifs"};
    }

    private Long nombre(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }
}
