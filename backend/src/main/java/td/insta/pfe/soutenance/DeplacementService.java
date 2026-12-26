package td.insta.pfe.soutenance;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.PlanningDtos.DemandeDeplacement;
import td.insta.pfe.soutenance.PlanningDtos.PlaceCreneau;
import td.insta.pfe.soutenance.PlanningDtos.PlaceSalle;
import td.insta.pfe.soutenance.PlanningDtos.Places;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Déplacement manuel d'une soutenance d'un planning brouillon (US-44, BF-19), par le responsable de
 * la filière ou l'administrateur. Le serveur décide toujours : l'écran ne fait qu'afficher l'état
 * des cases qu'il lui a calculé.
 *
 * <p>Règles provisoires (H-23, choix de l'étudiant, à confirmer auprès de l'INSTA) : seul un
 * brouillon s'ajuste ; le jury est conservé ; la soutenance reste dans les créneaux de sa filière ;
 * pas d'échange direct de deux soutenances. Choix techniques : le déplacement est vérifié avec les
 * données du moment, et les constats des soutenances non placées ne sont pas recalculés.
 *
 * <p>Un déplacement prend le verrou des calculs le temps de la transaction ({@link VerrouPlanning}),
 * et la version du planning est incrémentée à chaque déplacement, même si les pénalités ne changent
 * pas : un second écran resté sur l'ancienne version est refusé.
 */
@Service
@Transactional
public class DeplacementService {

    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H 'h' mm")
            .withZone(ZoneId.of("Africa/Ndjamena"));
    private static final String RECHARGE = " : la page va se recharger.";

    private final PlanningRepository plannings;
    private final SoutenanceRepository soutenances;
    private final UtilisateurRepository utilisateurs;
    private final PerimetreFilieres perimetre;
    private final PlanningService planningService;
    private final JuresAutorisesService juresAutorises;
    private final VerificateurContraintes verificateur;
    private final SolveurTimefold timefold;
    private final VerrouPlanning verrou;
    private final EntityManager entityManager;
    private final TransactionTemplate transaction;

    public DeplacementService(PlanningRepository plannings, SoutenanceRepository soutenances,
            UtilisateurRepository utilisateurs, PerimetreFilieres perimetre, PlanningService planningService,
            JuresAutorisesService juresAutorises, VerificateurContraintes verificateur, SolveurTimefold timefold,
            VerrouPlanning verrou, EntityManager entityManager, PlatformTransactionManager transactions) {
        this.plannings = plannings;
        this.soutenances = soutenances;
        this.utilisateurs = utilisateurs;
        this.perimetre = perimetre;
        this.planningService = planningService;
        this.juresAutorises = juresAutorises;
        this.verificateur = verificateur;
        this.timefold = timefold;
        this.verrou = verrou;
        this.entityManager = entityManager;
        this.transaction = new TransactionTemplate(transactions);
    }

    /** Le planning lu avec les données du moment, et le contrôle qui en découle. */
    private record Contexte(Planning planning, Filiere filiere, AnneeUniversitaire annee, List<Creneau> creneaux,
            List<Salle> salles, ProblemePlanning probleme, ControleDeplacement controle) {
    }

    /** État de chaque case de la grille pour cette soutenance : possible, ou la raison du refus. */
    @Transactional(readOnly = true)
    public Places places(Long utilisateurId, Long planningId, Long soutenanceId) {
        Contexte ctx = contexte(utilisateurId, planningId);
        Soutenance soutenance = soutenance(ctx.planning(), soutenanceId);
        List<PlaceCreneau> creneaux = new ArrayList<>();
        for (Creneau c : ctx.creneaux()) {
            String jury = ctx.controle().raisonJury(soutenance, c);
            List<PlaceSalle> salles = new ArrayList<>();
            for (Salle salle : ctx.salles()) {
                boolean actuelle = c.getId().equals(soutenance.getCreneau().getId())
                        && salle.getId().equals(soutenance.getSalle().getId());
                String raison = actuelle ? null
                        : jury != null ? jury : ctx.controle().raisonSalle(soutenance, c, salle);
                salles.add(new PlaceSalle(salle.getId(), salle.getNom(), raison == null, actuelle, raison));
            }
            creneaux.add(new PlaceCreneau(c.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin(), salles));
        }
        return new Places(ctx.planning().getVersion(), soutenance.getId(), creneaux);
    }

    /**
     * Hors transaction en production ({@code SUPPORTS}) : le verrou n'est rendu qu'une fois la
     * transaction du déplacement validée, comme pour la génération.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public PlanningFiliere deplacer(Long utilisateurId, Long planningId, Long soutenanceId,
            DemandeDeplacement demande) {
        if (!verrou.prendreAjustement()) {
            throw conflit(verrou.enCours().isPresent() ? planningService.messageCalculEnCours(utilisateurId)
                    : "Un autre ajustement de planning est en cours : réessayez dans un instant.");
        }
        try {
            return transaction.execute(t -> appliquer(utilisateurId, planningId, soutenanceId, demande));
        } finally {
            verrou.rendreAjustement();
        }
    }

    private PlanningFiliere appliquer(Long utilisateurId, Long planningId, Long soutenanceId,
            DemandeDeplacement demande) {
        Contexte ctx = contexte(utilisateurId, planningId);
        Planning planning = ctx.planning();
        String code = ctx.filiere().getCode();
        if (planning.getVersion() != demande.version()) {
            throw conflit("Le planning de " + code + " a changé depuis votre affichage" + dernier(planning)
                    + RECHARGE);
        }
        if (planning.getSoutenances().stream().anyMatch(s -> s.getStatut() != StatutSoutenance.BROUILLON)) {
            throw conflit("Le planning de " + code + " est publié : seul un brouillon s'ajuste.");
        }
        Soutenance soutenance = soutenance(planning, soutenanceId);
        Creneau creneau = ctx.creneaux().stream().filter(c -> c.getId().equals(demande.creneauId())).findFirst()
                .orElseThrow(() -> conflit("Ce créneau n'appartient pas à la période de " + code + "."));
        Salle salle = ctx.salles().stream().filter(s -> s.getId().equals(demande.salleId())).findFirst()
                .orElseThrow(() -> conflit("Cette salle n'est plus active."));
        if (creneau.getId().equals(soutenance.getCreneau().getId())
                && salle.getId().equals(soutenance.getSalle().getId())) {
            // Reposée à sa place : rien ne change, ni trace ni nouvelle version.
            return planningService.vue(ctx.filiere(), ctx.annee(), utilisateurId);
        }
        String raison = ctx.controle().raison(soutenance, creneau, salle);
        if (raison != null) {
            throw conflit(raison);
        }
        ResultatPlanning avant = resultat(planning);
        ResultatPlanning apres = deplace(avant, soutenance.getProjet().getId(), creneau.getId(), salle.getId());
        List<String> nouvelles = nouvelles(verificateur.violations(ctx.probleme(), avant),
                verificateur.violations(ctx.probleme(), apres));
        if (!nouvelles.isEmpty()) {
            throw conflit("Déplacement refusé : " + nouvelles.getFirst());
        }

        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        // Incrément immédiat, même si les pénalités ne changent pas : la réponse porte la nouvelle version.
        entityManager.lock(planning, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        planning.ajouter(new AjustementSoutenance(planning, soutenance, creneau, salle, auteur));
        soutenance.deplacer(creneau, salle);
        ScoreSouple.Penalites penalites = ScoreSouple.calculer(ctx.probleme(), apres);
        planning.noter(penalites, penalites.total(timefold.poids()));
        entityManager.flush();
        return planningService.vue(ctx.filiere(), ctx.annee(), utilisateurId);
    }

    private Contexte contexte(Long utilisateurId, Long planningId) {
        Planning planning = plannings.findById(planningId).orElseThrow(() -> conflit(
                "Ce planning n'existe plus : il a été généré à nouveau ou supprimé" + RECHARGE));
        Filiere filiere = perimetre.filiere(utilisateurId, planning.getFiliere().getId());
        AnneeUniversitaire annee = planning.getAnnee();
        List<Creneau> creneaux = planningService.creneauxDe(filiere, annee);
        List<Salle> salles = planningService.sallesDe(planning);
        List<Utilisateur> jures = juresAutorises.juresActifs(filiere.getId(), annee.getId()).orElse(List.of());
        List<Projet> projets = Stream.concat(planning.getSoutenances().stream().map(Soutenance::getProjet),
                planning.getNonPlacees().stream().map(SoutenanceNonPlacee::getProjet)).toList();
        ProblemePlanning probleme = planningService.probleme(filiere, annee, projets, creneaux, salles, jures);
        Set<Long> siennes = perimetre.de(utilisateurId).stream().map(Filiere::getId).collect(Collectors.toSet());
        Set<Long> actives = planningService.sallesActives().stream().map(Salle::getId).collect(Collectors.toSet());
        ControleDeplacement controle = new ControleDeplacement(probleme, planning,
                soutenances.desAutresFilieres(annee.getId(), filiere.getId()), siennes, actives);
        return new Contexte(planning, filiere, annee, creneaux, salles, probleme, controle);
    }

    private static Soutenance soutenance(Planning planning, Long soutenanceId) {
        return planning.getSoutenances().stream().filter(s -> s.getId().equals(soutenanceId)).findFirst()
                .orElseThrow(() -> conflit("Cette soutenance n'est plus dans le planning" + RECHARGE));
    }

    private static String dernier(Planning planning) {
        List<AjustementSoutenance> ajustements = planning.getAjustements();
        if (ajustements.isEmpty()) {
            return "";
        }
        AjustementSoutenance a = ajustements.getLast();
        return " (dernier déplacement par " + PlanningDtos.nom(a.getAuteur()) + " à " + HEURE.format(a.getDate())
                + ")";
    }

    /** Le planning enregistré, sous la forme que lit le vérificateur des contraintes dures. */
    static ResultatPlanning resultat(Planning planning) {
        List<Placement> placements = planning.getSoutenances().stream().map(s -> {
            Map<RoleJury, Personne> jury = new EnumMap<>(RoleJury.class);
            s.getMembres().forEach(m -> jury.put(m.getRole(),
                    new Personne(m.getUtilisateur().getId(), PlanningDtos.nom(m.getUtilisateur()))));
            return new Placement(s.getProjet().getId(), s.getCreneau().getId(), s.getSalle().getId(), jury);
        }).toList();
        List<NonPlace> nonPlaces = planning.getNonPlacees().stream()
                .map(n -> new NonPlace(n.getProjet().getId())).toList();
        return new ResultatPlanning(placements, nonPlaces, planning.getDureeMs());
    }

    static ResultatPlanning deplace(ResultatPlanning resultat, long projetId, long creneauId, long salleId) {
        List<Placement> placements = resultat.placements().stream()
                .map(p -> p.projetId() == projetId ? new Placement(projetId, creneauId, salleId, p.jury()) : p)
                .toList();
        return new ResultatPlanning(placements, resultat.nonPlaces(), resultat.dureeMs());
    }

    /**
     * Les violations qui n'existaient pas avant le déplacement. Celles qui existaient déjà (une
     * disponibilité retirée depuis la génération, par exemple) ne bloquent pas un autre déplacement.
     */
    static List<String> nouvelles(List<String> avant, List<String> apres) {
        Map<String, Integer> restantes = new HashMap<>();
        avant.forEach(v -> restantes.merge(v, 1, Integer::sum));
        List<String> nouvelles = new ArrayList<>();
        for (String v : apres) {
            if (restantes.getOrDefault(v, 0) > 0) {
                restantes.merge(v, -1, Integer::sum);
            } else {
                nouvelles.add(v);
            }
        }
        return nouvelles;
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
