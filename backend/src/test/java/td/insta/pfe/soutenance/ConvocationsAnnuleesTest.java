package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneesArchivees;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.ConvocationsDtos.DemandeConvocations;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * US-78 : si la transaction de la demande échoue, aucune convocation ne part et l'envoi n'est pas
 * marqué en cours. Sans transaction de test, pour que la fin de la transaction se passe vraiment ;
 * elle est annulée, donc rien ne reste en base.
 */
@SpringBootTest
class ConvocationsAnnuleesTest {

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private ConvocationService service;

    @Autowired
    private EnvoisEnCours enCours;

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private JavaMailSender serveur;

    @Test
    void aucunEnvoiSiLaTransactionEchoue() {
        AtomicLong envoi = new AtomicLong();
        transaction.executeWithoutResult(t -> {
            Utilisateur admin = persister(new Utilisateur("Admin", "Annulation", "admin.annulation@insta.example",
                    "x", Role.ADMINISTRATEUR));
            Utilisateur encadrant = persister(new Utilisateur("Saleh", "Idriss", "idriss.annulation@insta.example",
                    "x", Role.ENSEIGNANT));
            Utilisateur etudiant = persister(new Utilisateur("Ahmat", "Hawa", "hawa.annulation@insta.example", "x",
                    Role.ETUDIANT));
            Departement d = persister(new Departement("ANN", "Département d'essai"));
            Filiere f = persister(new Filiere("ANN", "Filière d'essai", Niveau.LICENCE, d, null));
            LocalDate debut = LocalDate.of(2026, 9, 1);
            AnneeUniversitaire annee = persister(new AnneeUniversitaire("2090-2091", debut, debut.plusDays(300)));
            Sujet s = new Sujet(encadrant, annee, new Sujet.Contenu("Sujet d'essai", "Une description",
                    "Des objectifs", null, "Réseaux", 1, java.util.List.of(f), java.util.List.of("Linux")));
            s.soumettre();
            s.valider(admin);
            Projet projet = persister(new Projet(persister(new Groupe(annee, f, etudiant)), persister(s)));
            PlanningsEssai.uneSoutenance(em, f, annee, projet, admin, true);
            AnneesArchivees.rendreActive(em, jdbc, annee, true);
            long planning = jdbc.queryForObject("select id from planning where filiere_id = ?", Long.class, f.getId());
            service.envoyer(admin.getId(), planning, new DemandeConvocations(
                    jdbc.queryForObject("select version from planning where id = ?", Long.class, planning)));
            envoi.set(jdbc.queryForObject("select id from envoi_convocations where planning_id = ?", Long.class,
                    planning));
            assertThat(enCours.contient(envoi.get())).isTrue();
            t.setRollbackOnly();
        });

        assertThat(enCours.contient(envoi.get())).isFalse();
        verify(serveur, after(500).never()).send(any(SimpleMailMessage.class));
        assertThat(jdbc.queryForObject("select count(*) from envoi_convocations", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from utilisateur where email like '%.annulation@%'",
                Long.class)).isZero();
    }

    private <T> T persister(T entite) {
        em.persist(entite);
        return entite;
    }
}
