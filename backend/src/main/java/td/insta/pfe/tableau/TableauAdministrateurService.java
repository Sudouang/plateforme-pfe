package td.insta.pfe.tableau;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.structure.Departement;
import td.insta.pfe.structure.DepartementRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.tableau.TableauDtos.Activite;
import td.insta.pfe.tableau.TableauDtos.ComptesDepartement;
import td.insta.pfe.tableau.TableauDtos.ComptesFiliere;
import td.insta.pfe.tableau.TableauDtos.ComptesRole;
import td.insta.pfe.tableau.TableauDtos.TableauAdministrateur;
import td.insta.pfe.utilisateur.Role;

/**
 * Tableau de bord d'utilisation de l'administrateur (US-37) : comptes par rôle avec leurs
 * connexions récentes, étudiants actifs par filière, enseignants et responsables actifs par
 * département, et l'activité des derniers jours. Seules des mesures agrégées sont lues.
 */
@Service
@Transactional(readOnly = true)
public class TableauAdministrateurService {

    /** Un compte est « connecté récemment » s'il s'est connecté dans ce délai. */
    static final int JOURS_CONNEXION = 30;
    static final int JOURS_ACTIVITE = 7;

    private static final String CONNEXIONS = "sum(case when u.derniereConnexion >= :depuis then 1 else 0 end), "
            + "sum(case when u.derniereConnexion is null then 1 else 0 end)";

    private final EntityManager entites;
    private final DepartementRepository departements;
    private final FiliereRepository filieres;
    private final AnneeUniversitaireRepository annees;
    private final AnciensEtudiants anciens;

    public TableauAdministrateurService(EntityManager entites, DepartementRepository departements,
            FiliereRepository filieres, AnneeUniversitaireRepository annees, AnciensEtudiants anciens) {
        this.entites = entites;
        this.departements = departements;
        this.filieres = filieres;
        this.annees = annees;
        this.anciens = anciens;
    }

    public TableauAdministrateur tableau() {
        Instant maintenant = Instant.now();
        Instant connexion = maintenant.minus(Duration.ofDays(JOURS_CONNEXION));
        List<ComptesRole> roles = roles(connexion);
        int actifs = roles.stream().mapToInt(ComptesRole::actifs).sum();
        return new TableauAdministrateur(actifs, JOURS_CONNEXION, roles, departements(connexion), JOURS_ACTIVITE,
                activite(maintenant.minus(Duration.ofDays(JOURS_ACTIVITE))));
    }

    private List<ComptesRole> roles(Instant depuis) {
        Map<Role, int[]> parRole = new EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            parRole.put(r, new int[4]);
        }
        for (Object[] ligne : lignes("select u.role, u.actif, count(u), " + CONNEXIONS
                + " from Utilisateur u group by u.role, u.actif", depuis)) {
            int[] c = parRole.get((Role) ligne[0]);
            if ((Boolean) ligne[1]) {
                c[0] = entier(ligne[2]);
                c[2] = entier(ligne[3]);
                c[3] = entier(ligne[4]);
            } else {
                c[1] = entier(ligne[2]);
            }
        }
        return parRole.entrySet().stream()
                .map(e -> new ComptesRole(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2],
                        e.getValue()[3]))
                .toList();
    }

    private List<ComptesDepartement> departements(Instant depuis) {
        Map<Long, int[]> etudiants = new HashMap<>();
        for (Object[] ligne : lignes("select p.filiere.id, count(p), " + CONNEXIONS
                + " from ProfilEtudiant p join p.utilisateur u where u.actif = true group by p.filiere.id", depuis)) {
            etudiants.put((Long) ligne[0], new int[] {entier(ligne[1]), entier(ligne[2]), entier(ligne[3])});
        }
        Map<Long, int[]> enseignants = new HashMap<>();
        for (Object[] ligne : entites.createQuery("select p.departement.id, u.role, count(p) from ProfilEnseignant p"
                + " join p.utilisateur u where u.actif = true group by p.departement.id, u.role", Object[].class)
                .getResultList()) {
            int[] c = enseignants.computeIfAbsent((Long) ligne[0], k -> new int[2]);
            c[ligne[1] == Role.RESPONSABLE ? 1 : 0] += entier(ligne[2]);
        }
        List<Filiere> toutes = filieres.findAllByOrderByNomAsc();
        Map<Long, Integer> dejaSoutenu = dejaSoutenu(toutes);
        Map<Long, List<ComptesFiliere>> parDepartement = new HashMap<>();
        for (Filiere f : toutes) {
            int[] c = etudiants.getOrDefault(f.getId(), new int[3]);
            if (f.isActif() || c[0] > 0) {
                parDepartement.computeIfAbsent(f.getDepartement().getId(), k -> new ArrayList<>())
                        .add(new ComptesFiliere(f.getId(), f.getCode(), f.getNom(), f.isActif(), c[0],
                                dejaSoutenu.getOrDefault(f.getId(), 0), c[1], c[2]));
            }
        }
        List<ComptesDepartement> liste = new ArrayList<>();
        for (Departement d : departements.findAllByOrderByNomAsc()) {
            int[] c = enseignants.getOrDefault(d.getId(), new int[2]);
            List<ComptesFiliere> siennes = parDepartement.getOrDefault(d.getId(), List.of());
            boolean comptes = c[0] + c[1] > 0 || siennes.stream().anyMatch(f -> f.etudiants() > 0);
            if (d.isActif() || comptes) {
                liste.add(new ComptesDepartement(d.getId(), d.getCode(), d.getNom(), d.isActif(), c[0], c[1],
                        siennes));
            }
        }
        return liste;
    }

    /** Par filière, les comptes actifs d'étudiants qui ont soutenu et ne sont pas réinscrits cette année. */
    private Map<Long, Integer> dejaSoutenu(List<Filiere> toutes) {
        Map<Long, Integer> nombres = new HashMap<>();
        annees.findByActiveTrue().ifPresent(annee -> {
            Set<Long> actifs = new HashSet<>(entites.createQuery("select u.id from Utilisateur u where u.actif = true"
                    + " and u.role = td.insta.pfe.utilisateur.Role.ETUDIANT", Long.class).getResultList());
            anciens.de(toutes.stream().map(Filiere::getId).toList(), annee).stream()
                    .filter(a -> a.estRetire() && actifs.contains(a.etudiantId()))
                    .forEach(a -> nombres.merge(a.filiereId(), 1, Integer::sum));
        });
        return nombres;
    }

    private Activite activite(Instant depuis) {
        return new Activite(compter("select count(s) from Sujet s where s.dateSoumission >= :depuis", depuis),
                compter("select count(l) from Livrable l where l.deposeLe >= :depuis", depuis),
                compter("select count(l) from Livrable l where l.reluLe >= :depuis", depuis),
                compter("select count(r) from Reunion r where r.creeLe >= :depuis", depuis),
                compter("select count(u) from Utilisateur u where u.dateCreation >= :depuis", depuis));
    }

    private List<Object[]> lignes(String jpql, Instant depuis) {
        return entites.createQuery(jpql, Object[].class).setParameter("depuis", depuis).getResultList();
    }

    private int compter(String jpql, Instant depuis) {
        return entites.createQuery(jpql, Long.class).setParameter("depuis", depuis).getSingleResult().intValue();
    }

    private static int entier(Object nombre) {
        return nombre == null ? 0 : ((Number) nombre).intValue();
    }
}
