package td.insta.pfe.soutenance;

import static td.insta.pfe.soutenance.AjustementsPlanning.conflit;
import static td.insta.pfe.soutenance.AjustementsPlanning.soutenance;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.soutenance.AjustementsPlanning.Contexte;
import td.insta.pfe.soutenance.PlanningDtos.DemandeDeplacement;
import td.insta.pfe.soutenance.PlanningDtos.PlaceCreneau;
import td.insta.pfe.soutenance.PlanningDtos.PlaceSalle;
import td.insta.pfe.soutenance.PlanningDtos.Places;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;

/**
 * Déplacement manuel d'une soutenance d'un planning brouillon (US-44, BF-19), par le responsable de
 * la filière ou l'administrateur. Le serveur décide toujours : l'écran ne fait qu'afficher l'état
 * des cases qu'il lui a calculé.
 *
 * <p>Règles provisoires (H-23, choix de l'étudiant, à confirmer auprès de l'INSTA) : seul un
 * brouillon s'ajuste ; le jury est conservé ; la soutenance reste dans les créneaux de sa filière ;
 * pas d'échange direct de deux soutenances. Choix techniques : le déplacement est vérifié avec les
 * données du moment, et les constats des soutenances non placées ne sont pas recalculés. Verrou,
 * version et filet des contraintes dures : {@link AjustementsPlanning}.
 */
@Service
@Transactional
public class DeplacementService {

    private final AjustementsPlanning ajustements;

    public DeplacementService(AjustementsPlanning ajustements) {
        this.ajustements = ajustements;
    }

    /** État de chaque case de la grille pour cette soutenance : possible, ou la raison du refus. */
    @Transactional(readOnly = true)
    public Places places(Long utilisateurId, Long planningId, Long soutenanceId) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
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
        return ajustements.sousVerrou(utilisateurId,
                () -> appliquer(utilisateurId, planningId, soutenanceId, demande));
    }

    private PlanningFiliere appliquer(Long utilisateurId, Long planningId, Long soutenanceId,
            DemandeDeplacement demande) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Planning planning = ctx.planning();
        String code = ctx.filiere().getCode();
        ajustements.verifierModifiable(ctx, demande.version());
        Soutenance soutenance = soutenance(planning, soutenanceId);
        Creneau creneau = ctx.creneaux().stream().filter(c -> c.getId().equals(demande.creneauId())).findFirst()
                .orElseThrow(() -> conflit("Ce créneau n'appartient pas à la période de " + code + "."));
        Salle salle = ctx.salles().stream().filter(s -> s.getId().equals(demande.salleId())).findFirst()
                .orElseThrow(() -> conflit("Cette salle n'est plus active."));
        if (creneau.getId().equals(soutenance.getCreneau().getId())
                && salle.getId().equals(soutenance.getSalle().getId())) {
            // Reposée à sa place : rien ne change, ni trace ni nouvelle version.
            return ajustements.vue(ctx, utilisateurId);
        }
        String raison = ctx.controle().raison(soutenance, creneau, salle);
        if (raison != null) {
            throw conflit(raison);
        }
        ResultatPlanning avant = AjustementsPlanning.resultat(planning);
        ResultatPlanning apres = deplace(avant, soutenance.getProjet().getId(), creneau.getId(), salle.getId());
        ajustements.refuserNouvellesViolations(ctx, avant, apres, UnaryOperator.identity(), "Déplacement refusé");

        var auteur = ajustements.utilisateur(utilisateurId);
        // Incrément immédiat, même si les pénalités ne changent pas : la réponse porte la nouvelle version.
        ajustements.nouvelleVersion(planning);
        planning.ajouter(AjustementSoutenance.deplacement(planning, soutenance, creneau, salle, auteur));
        soutenance.deplacer(creneau, salle);
        return ajustements.terminer(ctx, apres, utilisateurId);
    }

    static ResultatPlanning deplace(ResultatPlanning resultat, long projetId, long creneauId, long salleId) {
        List<Placement> placements = resultat.placements().stream()
                .map(p -> p.projetId() == projetId ? new Placement(projetId, creneauId, salleId, p.jury()) : p)
                .toList();
        return new ResultatPlanning(placements, resultat.nonPlaces(), resultat.dureeMs());
    }
}
