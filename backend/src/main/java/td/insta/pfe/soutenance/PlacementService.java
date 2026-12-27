package td.insta.pfe.soutenance;

import static td.insta.pfe.soutenance.AjustementsPlanning.conflit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.AjustementsPlanning.Contexte;
import td.insta.pfe.soutenance.CompositionJury.Place;
import td.insta.pfe.soutenance.PlanningDtos.ChoixJure;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlacement;
import td.insta.pfe.soutenance.PlanningDtos.MembrePropose;
import td.insta.pfe.soutenance.PlanningDtos.PlaceCreneau;
import td.insta.pfe.soutenance.PlanningDtos.PlaceSalle;
import td.insta.pfe.soutenance.PlanningDtos.PlacesProjet;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.PlanningDtos.PropositionJury;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Placement à la main d'une soutenance non placée d'un planning brouillon (US-77, BF-19), par le
 * responsable de la filière ou l'administrateur, sans tout régénérer.
 *
 * <p>Règles provisoires (H-25, choix de l'étudiant, à confirmer auprès de l'INSTA) : la soutenance
 * prend un créneau de la période de sa filière et une salle active libre ; son jury suit la
 * composition habituelle ({@link CompositionJury}), président et rapporteur choisis parmi les jurés
 * autorisés actifs, plus l'encadrant interne d'office ou un examinateur de l'INSTA si l'encadrant est
 * externe ; le jury proposé suit la règle du glouton et reste modifiable ; un projet abandonné depuis
 * la génération ne se place pas. Le projet est lu tel qu'il est maintenant : si son encadrant a
 * changé, c'est le nouvel encadrant qui siège.
 *
 * <p>Tout est contrôlé avec les données du moment, puis le vérificateur des contraintes dures ne
 * refuse que les violations nouvelles. Verrou, version et pénalités : {@link AjustementsPlanning}.
 */
@Service
@Transactional
public class PlacementService {

    private final AjustementsPlanning ajustements;
    private final CompositionJury composition;
    private final UtilisateurRepository utilisateurs;

    public PlacementService(AjustementsPlanning ajustements, CompositionJury composition,
            UtilisateurRepository utilisateurs) {
        this.ajustements = ajustements;
        this.composition = composition;
        this.utilisateurs = utilisateurs;
    }

    /** Chaque créneau de la période et chaque salle active : possible, ou la raison du refus. */
    @Transactional(readOnly = true)
    public PlacesProjet places(Long utilisateurId, Long planningId, Long projetId) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Projet projet = aPlacer(ctx, projetId);
        ProjetAPlacer p = projetAPlacer(ctx, projet);
        int libres = libres(p).size();
        List<PlaceCreneau> creneaux = new ArrayList<>();
        for (Creneau c : ctx.creneaux()) {
            String encadrant = raisonEncadrant(ctx, projet, p, c);
            String jures = encadrant != null ? null : raisonJures(ctx, p, c, libres);
            List<PlaceSalle> salles = new ArrayList<>();
            for (Salle salle : ctx.salles()) {
                String raison = encadrant != null ? encadrant
                        : premiere(ctx.controle().raisonSalle(null, c, salle), jures);
                salles.add(new PlaceSalle(salle.getId(), salle.getNom(), raison == null, false, raison));
            }
            creneaux.add(new PlaceCreneau(c.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin(), salles));
        }
        return new PlacesProjet(ctx.planning().getVersion(), projet.getId(), creneaux);
    }

    /** Le jury proposé pour cette place, selon la règle du glouton, et les jurés qui peuvent le modifier. */
    @Transactional(readOnly = true)
    public PropositionJury proposition(Long utilisateurId, Long planningId, Long projetId, Long creneauId,
            Long salleId) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Projet projet = aPlacer(ctx, projetId);
        ProjetAPlacer p = projetAPlacer(ctx, projet);
        Creneau creneau = creneau(ctx, creneauId);
        Salle salle = salle(ctx, salleId);
        String raison = premiere(raisonEncadrant(ctx, projet, p, creneau), ctx.controle().raisonSalle(null, creneau,
                salle), raisonJures(ctx, p, creneau, libres(p).size()));
        if (raison != null) {
            throw conflit(raison);
        }
        List<Personne> candidats = candidats(ctx, p, creneau);
        Map<RoleJury, Personne> jury = composition.composer(composition.places(p), candidats);
        List<MembrePropose> membres = composition.places(p).stream()
                .map(place -> new MembrePropose(place.role(), jury.get(place.role()).id(),
                        jury.get(place.role()).nom(), !place.libre()))
                .toList();

        Map<Long, Integer> jurys = jurys(ctx.planning());
        Set<Long> possibles = candidats.stream().map(Personne::id).collect(Collectors.toSet());
        List<ChoixJure> jures = new ArrayList<>();
        candidats.forEach(c -> jures.add(
                new ChoixJure(c.id(), c.nom(), jurys.getOrDefault(c.id(), 0), false, true, null, null)));
        ctx.jures().stream().filter(u -> u.getId() != p.encadrant().id() && !possibles.contains(u.getId()))
                .sorted(Comparator.comparing(PlanningDtos::nom))
                .forEach(u -> jures.add(new ChoixJure(u.getId(), PlanningDtos.nom(u), jurys.getOrDefault(u.getId(), 0),
                        false, false, null, ctx.controle().raisonEntrant(u, RoleJury.PRESIDENT, creneau.plage()))));
        return new PropositionJury(ctx.planning().getVersion(), projet.getId(), creneau.getId(), salle.getId(), membres,
                jures);
    }

    /**
     * Hors transaction en production ({@code SUPPORTS}) : le verrou n'est rendu qu'une fois la
     * transaction du placement validée, comme pour la génération.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public PlanningFiliere placer(Long utilisateurId, Long planningId, Long projetId, DemandePlacement demande) {
        return ajustements.sousVerrou(utilisateurId, () -> appliquer(utilisateurId, planningId, projetId, demande));
    }

    private PlanningFiliere appliquer(Long utilisateurId, Long planningId, Long projetId, DemandePlacement demande) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Planning planning = ctx.planning();
        SoutenanceNonPlacee nonPlacee = nonPlacee(ctx, projetId);
        ajustements.verifierModifiable(ctx, demande.version());
        Projet projet = nonPlacee.getProjet();
        refuserAbandonne(projet);
        ProjetAPlacer p = projetAPlacer(ctx, projet);
        Map<RoleJury, Utilisateur> choisis = jury(p, demande.jury());
        Creneau creneau = creneau(ctx, demande.creneauId());
        Salle salle = salle(ctx, demande.salleId());

        String raison = premiere(raisonEncadrant(ctx, projet, p, creneau), ctx.controle().raisonSalle(null, creneau, salle));
        for (Map.Entry<RoleJury, Utilisateur> e : choisis.entrySet()) {
            Utilisateur u = e.getValue();
            raison = premiere(raison, ctx.controle().autorise(u) ? null
                    : PlanningDtos.nom(u) + " n'est pas dans les jurés autorisés actifs de " + ctx.filiere().getCode()
                            + ".",
                    ctx.controle().raisonEntrant(u, e.getKey(), creneau.plage()));
        }
        if (raison != null) {
            throw conflit(raison);
        }

        Map<RoleJury, Personne> jury = new EnumMap<>(RoleJury.class);
        for (Place place : composition.places(p)) {
            jury.put(place.role(), place.libre() ? personne(choisis.get(place.role())) : place.dOffice());
        }
        ResultatPlanning avant = AjustementsPlanning.resultat(planning);
        ResultatPlanning apres = place(avant, projet.getId(), creneau.getId(), salle.getId(), jury);
        ajustements.refuserNouvellesViolations(ctx, avant, apres, UnaryOperator.identity(), "Placement refusé");

        Utilisateur auteur = ajustements.utilisateur(utilisateurId);
        ajustements.nouvelleVersion(planning);
        Soutenance soutenance = new Soutenance(planning, projet, creneau, salle);
        if (p.encadrantInterne()) {
            soutenance.ajouterMembre(projet.getEncadrant(), RoleJury.ENCADRANT);
        }
        choisis.forEach((role, u) -> soutenance.ajouterMembre(u, role));
        planning.getNonPlacees().remove(nonPlacee);
        planning.ajouter(soutenance);
        planning.ajouter(AjustementSoutenance.placement(planning, soutenance, auteur));
        return ajustements.terminer(ctx, apres, utilisateurId);
    }

    /** Le projet d'une soutenance non placée de ce planning, s'il peut être placé. */
    private static Projet aPlacer(Contexte ctx, Long projetId) {
        Projet projet = nonPlacee(ctx, projetId).getProjet();
        refuserAbandonne(projet);
        return projet;
    }

    /**
     * La soutenance non placée de ce projet. Si elle vient d'être placée par quelqu'un d'autre, le
     * message le dit, avec son auteur et l'heure, et la page se recharge.
     */
    private static SoutenanceNonPlacee nonPlacee(Contexte ctx, Long projetId) {
        Planning planning = ctx.planning();
        return planning.getNonPlacees().stream().filter(n -> n.getProjet().getId().equals(projetId)).findFirst()
                .orElseThrow(() -> planning.getAjustements().stream()
                        .filter(a -> a.getType() == AjustementSoutenance.Type.PLACEMENT
                                && a.getProjet().getId().equals(projetId))
                        .reduce((premier, second) -> second)
                        .map(a -> conflit("« " + a.getProjet().getSujet().getTitre() + " » vient d'être placée par "
                                + PlanningDtos.nom(a.getAuteur()) + " à " + AjustementsPlanning.heure(a.getDate())
                                + AjustementsPlanning.RECHARGE))
                        .orElseGet(() -> conflit("Cette soutenance n'est plus parmi les non placées de "
                                + ctx.filiere().getCode() + AjustementsPlanning.RECHARGE)));
    }

    private static void refuserAbandonne(Projet projet) {
        if (projet.getEtat() == EtatProjet.ABANDONNE) {
            throw conflit("Le projet « " + projet.getSujet().getTitre()
                    + " » a été abandonné depuis la génération : sa soutenance ne se place pas.");
        }
    }

    /** Le projet tel que le lit le contrôle, avec son encadrant actuel. */
    private static ProjetAPlacer projetAPlacer(Contexte ctx, Projet projet) {
        return ctx.probleme().projets().stream().filter(p -> p.id() == projet.getId()).findFirst().orElseThrow();
    }

    private static Creneau creneau(Contexte ctx, Long creneauId) {
        return ctx.creneaux().stream().filter(c -> c.getId().equals(creneauId)).findFirst()
                .orElseThrow(() -> conflit("Ce créneau n'appartient pas à la période de " + ctx.filiere().getCode()
                        + "."));
    }

    private static Salle salle(Contexte ctx, Long salleId) {
        return ctx.salles().stream().filter(s -> s.getId().equals(salleId)).findFirst()
                .orElseThrow(() -> conflit("Cette salle n'est plus active."));
    }

    private List<Place> libres(ProjetAPlacer p) {
        return composition.places(p).stream().filter(Place::libre).toList();
    }

    private static String raisonEncadrant(Contexte ctx, Projet projet, ProjetAPlacer p, Creneau creneau) {
        return p.encadrantInterne() ? ctx.controle().raisonEncadrant(projet.getEncadrant(), creneau.plage()) : null;
    }

    /** Il manque des jurés autorisés disponibles et libres à cette heure ; {@code null} sinon. */
    private String raisonJures(Contexte ctx, ProjetAPlacer p, Creneau creneau, int libres) {
        List<Personne> candidats = candidats(ctx, p, creneau);
        if (candidats.size() >= libres) {
            return null;
        }
        String encadrant = p.encadrantInterne() ? " en plus de l'encadrant" : " (encadrant externe)";
        String qui = candidats.isEmpty() ? "aucun ne l'est"
                : candidats.size() + " seulement " + (candidats.size() > 1 ? "le sont" : "l'est") + " ("
                        + DiagnosticNonPlacees.noms(candidats.stream().map(Personne::nom).toList()) + ")";
        return "Jurés insuffisants à cette heure : il faut " + libres
                + " jurés autorisés disponibles et libres" + encadrant + " ; " + qui + ".";
    }

    /** Les jurés qui peuvent siéger à cette heure, dans l'ordre de la règle du glouton. */
    private List<Personne> candidats(Contexte ctx, ProjetAPlacer p, Creneau creneau) {
        Map<Long, Utilisateur> parId = ctx.jures().stream()
                .collect(Collectors.toMap(Utilisateur::getId, u -> u, (a, b) -> a));
        return composition.candidats(ctx.probleme().jures(), p.encadrant().id(),
                j -> ctx.controle().raisonEntrant(parId.get(j.id()), RoleJury.PRESIDENT, creneau.plage()) == null,
                charge(ctx));
    }

    /**
     * La charge comme la compte le glouton : tous les projets encadrés dans la filière, placés ou non,
     * sauf les projets abandonnés non placés, plus les places de jury tenues dans ce planning.
     */
    private Map<Long, Integer> charge(Contexte ctx) {
        Set<Long> abandonnes = ctx.planning().getNonPlacees().stream().map(SoutenanceNonPlacee::getProjet)
                .filter(projet -> projet.getEtat() == EtatProjet.ABANDONNE).map(Projet::getId)
                .collect(Collectors.toSet());
        Map<Long, Integer> charge = new HashMap<>(composition.chargeInitiale(
                ctx.probleme().projets().stream().filter(p -> !abandonnes.contains(p.id())).toList()));
        ctx.planning().getSoutenances().forEach(s -> s.getMembres().stream()
                .filter(m -> m.getRole() != RoleJury.ENCADRANT)
                .forEach(m -> charge.merge(m.getUtilisateur().getId(), 1, Integer::sum)));
        return charge;
    }

    /**
     * Le jury demandé : exactement une personne par place libre, toutes distinctes et différentes de
     * l'encadrant. Une demande mal formée reçoit une erreur 400.
     */
    private Map<RoleJury, Utilisateur> jury(ProjetAPlacer p, Map<String, Long> demande) {
        List<RoleJury> attendus = libres(p).stream().map(Place::role).toList();
        Map<RoleJury, Long> lus = new EnumMap<>(RoleJury.class);
        demande.forEach((cle, id) -> {
            RoleJury role;
            try {
                role = RoleJury.valueOf(cle);
            } catch (IllegalArgumentException e) {
                throw invalide("Rôle de jury inconnu : « " + cle + " ».");
            }
            if (!attendus.contains(role)) {
                throw invalide(role == RoleJury.ENCADRANT
                        ? "L'encadrant interne siège d'office : il ne se choisit pas."
                        : role == RoleJury.EXAMINATEUR
                                ? "Ce jury n'a pas d'examinateur : l'encadrant du projet est de l'INSTA."
                                : "Rôle inattendu dans ce jury : " + ControleAjustement.libelle(role) + ".");
            }
            lus.put(role, id);
        });
        for (RoleJury role : attendus) {
            if (lus.get(role) == null) {
                throw invalide("Jury incomplet : il manque " + (role == RoleJury.EXAMINATEUR ? "l'" : "le ")
                        + ControleAjustement.libelle(role) + ".");
            }
        }
        Set<Long> vus = new HashSet<>();
        Map<RoleJury, Utilisateur> jury = new EnumMap<>(RoleJury.class);
        for (RoleJury role : attendus) {
            Long id = lus.get(role);
            if (id == p.encadrant().id()) {
                throw invalide("L'encadrant siège d'office : il ne peut pas tenir aussi un autre rôle.");
            }
            if (!vus.add(id)) {
                throw invalide("Une même personne ne peut pas tenir deux rôles dans un jury.");
            }
            jury.put(role, utilisateurs.findById(id)
                    .orElseThrow(() -> conflit("Cette personne n'existe plus" + AjustementsPlanning.RECHARGE)));
        }
        return jury;
    }

    /** Nombre de jurys où chaque personne siège dans ce planning, tous rôles confondus. */
    private static Map<Long, Integer> jurys(Planning planning) {
        Map<Long, Integer> jurys = new HashMap<>();
        planning.getSoutenances().forEach(s -> s.getMembres()
                .forEach(m -> jurys.merge(m.getUtilisateur().getId(), 1, Integer::sum)));
        return jurys;
    }

    private static Personne personne(Utilisateur u) {
        return new Personne(u.getId(), PlanningDtos.nom(u));
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    /** La première raison non nulle. */
    private static String premiere(String... raisons) {
        return Stream.of(raisons).filter(Objects::nonNull).findFirst().orElse(null);
    }

    static ResultatPlanning place(ResultatPlanning resultat, long projetId, long creneauId, long salleId,
            Map<RoleJury, Personne> jury) {
        List<Placement> placements = new ArrayList<>(resultat.placements());
        placements.add(new Placement(projetId, creneauId, salleId, jury));
        List<NonPlace> nonPlaces = resultat.nonPlaces().stream().filter(n -> n.projetId() != projetId).toList();
        return new ResultatPlanning(placements, nonPlaces, resultat.dureeMs());
    }
}
