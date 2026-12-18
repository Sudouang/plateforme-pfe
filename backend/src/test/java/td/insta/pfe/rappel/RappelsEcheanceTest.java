package td.insta.pfe.rappel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;
import td.insta.pfe.annee.AnneeService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.GroupesEssai;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.Format;
import td.insta.pfe.livrable.Livrable;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.notification.NotificationRepository;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.structure.Niveau;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * US-33 : trois jours au plus avant la date limite d'un jalon, chaque étudiant actif d'un projet en
 * cours qui n'a encore rien déposé reçoit un rappel, une seule fois.
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class RappelsEcheanceTest {

    @Autowired
    private RappelsEcheance rappels;

    @Autowired
    private ApplicationEvents evenements;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private DepartementRepository departements;

    @Autowired
    private FiliereRepository filieres;

    @Autowired
    private ProfilEtudiantRepository profils;

    @Autowired
    private AnneeService anneeService;

    @Autowired
    private AnneeUniversitaireRepository annees;

    @Autowired
    private GroupeRepository groupes;

    @Autowired
    private SujetRepository sujets;

    @Autowired
    private ProjetRepository projets;

    @Autowired
    private JalonRepository jalons;

    @Autowired
    private LivrableRepository livrables;

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entites;

    private final LocalDate aujourdhui = Fuseau.aujourdhui();
    private Utilisateur responsable;
    private Utilisateur hawa;
    private Utilisateur ali;
    private Filiere rt;
    private AnneeUniversitaire annee;

    @BeforeEach
    void preparer() {
        responsable = utilisateurs.save(new Utilisateur("Oumar", "Brahim", "b.oumar@insta.example", "x",
                Role.RESPONSABLE));
        hawa = utilisateurs.save(new Utilisateur("Ahmat", "Hawa", "h.ahmat@insta.example", "x", Role.ENSEIGNANT));
        Departement gi = departements.save(new Departement("GI", "Génie informatique"));
        rt = filieres.save(new Filiere("RT", "Réseaux et télécommunications", Niveau.LICENCE, gi, responsable));
        Filiere glCree = filieres.save(new Filiere("GL", "Génie logiciel", Niveau.LICENCE, gi, null));
        ali = etudiant("Haggar", "Ali", "RT-001");
        Utilisateur fatime = etudiant("Ahmat", "Fatimé", "RT-002");
        Utilisateur moussa = etudiant("Youssouf", "Moussa", "RT-003");
        Utilisateur khadija = etudiant("Mahamat", "Khadija", "RT-004");
        LocalDate debut = aujourdhui.minusDays(60);
        anneeService.creer(new DemandeAnnee(debut.getYear() + "-" + (debut.getYear() + 1), debut,
                aujourdhui.plusDays(200)));
        annee = annees.findByActiveTrue().orElseThrow();
        // Fatimé a quitté la plateforme : son compte est désactivé.
        fatime.desactiver();
        Projet supervision = projets.save(new Projet(groupes.save(GroupesEssai.binome(annee, rt, ali, fatime)),
                sujet("Supervision d'un réseau")));
        Projet annuaire = projets.save(new Projet(groupes.save(new Groupe(annee, rt, moussa)),
                sujet("Annuaire du campus")));
        Projet messagerie = projets.save(new Projet(groupes.save(new Groupe(annee, rt, khadija)),
                sujet("Messagerie interne")));
        projets.flush();
        jdbc.update("update projet set etat = 'ABANDONNE' where id = ?", messagerie.getId());
        entites.clear();
        rt = filieres.findById(rt.getId()).orElseThrow();
        annee = annees.findById(annee.getId()).orElseThrow();
        responsable = utilisateurs.findById(responsable.getId()).orElseThrow();

        Jalon cahier = jalon(rt, "Cahier des charges", 3);
        jalon(rt, "Conception", 1);
        jalon(rt, "Rapport final", 4);
        jalon(rt, "Recette", 0);
        jalon(rt, "Bilan intermédiaire", -2);
        jalon(filieres.findById(glCree.getId()).orElseThrow(), "Cahier des charges", 2);
        Utilisateur deposant = utilisateurs.findById(moussa.getId()).orElseThrow();
        livrables.save(new Livrable(projets.findById(annuaire.getId()).orElseThrow(), cahier, 1, "cdc.pdf",
                Format.PDF, 1024, "livrables/" + UUID.randomUUID(), deposant));
        assertThat(supervision.getId()).isNotNull();
    }

    @Test
    void rappelleUneFoisLesEtudiantsSansDepotATroisJoursAuPlus() {
        assertThat(rappels.envoyer()).isEqualTo(3);
        assertThat(evenements.stream(EcheanceProche.class))
                .extracting(EcheanceProche::email, EcheanceProche::jalon, EcheanceProche::jours,
                        EcheanceProche::projet)
                .containsExactly(
                        tuple("rt-001@insta.example", "Conception", 1L, "Supervision d'un réseau"),
                        tuple("rt-003@insta.example", "Conception", 1L, "Annuaire du campus"),
                        tuple("rt-001@insta.example", "Cahier des charges", 3L, "Supervision d'un réseau"));
        // Chaque rappel laisse aussi une notification dans l'application.
        assertThat(notifications.findByDestinataireIdOrderByCreeLeDescIdDesc(ali.getId(), Pageable.unpaged())
                .map(n -> n.getTitre()).getContent())
                .hasSize(2)
                .allMatch(t -> t.startsWith("Échéance le "));

        // Un redémarrage le même jour ne renvoie rien ; le lendemain, seul « Rapport final » entre
        // dans les trois jours.
        rappels.rattraper();
        assertThat(evenements.stream(EcheanceProche.class)).hasSize(3);
        assertThat(rappels.envoyer(aujourdhui.plusDays(1))).isEqualTo(2);
        assertThat(evenements.stream(EcheanceProche.class).skip(3)).extracting(EcheanceProche::jalon)
                .containsOnly("Rapport final");
    }

    @Test
    void sansAnneeActiveRienNePart() {
        jdbc.update("update annee_universitaire set active = null");
        assertThat(rappels.envoyer()).isZero();
        assertThat(evenements.stream(EcheanceProche.class)).isEmpty();
    }

    private Jalon jalon(Filiere f, String nom, int dansJours) {
        return jalons.save(new Jalon(f, annee, nom, aujourdhui.plusDays(dansJours), responsable));
    }

    private Sujet sujet(String titre) {
        Sujet s = new Sujet(hawa, annee, new Sujet.Contenu(titre, "Une description", "Des objectifs", null,
                "Réseaux", 2, List.of(rt), List.of("Linux")));
        s.soumettre();
        s.valider(responsable);
        return sujets.save(s);
    }

    private Utilisateur etudiant(String nom, String prenom, String matricule) {
        Utilisateur u = utilisateurs.save(new Utilisateur(nom, prenom,
                matricule.toLowerCase() + "@insta.example", "x", Role.ETUDIANT));
        profils.save(new ProfilEtudiant(u, matricule, rt));
        return u;
    }
}
