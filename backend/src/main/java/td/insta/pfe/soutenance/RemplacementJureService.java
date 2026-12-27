package td.insta.pfe.soutenance;

import static td.insta.pfe.soutenance.AjustementsPlanning.conflit;
import static td.insta.pfe.soutenance.AjustementsPlanning.soutenance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.soutenance.AjustementsPlanning.Contexte;
import td.insta.pfe.soutenance.PlanningDtos.ChoixJure;
import td.insta.pfe.soutenance.PlanningDtos.ChoixJury;
import td.insta.pfe.soutenance.PlanningDtos.DemandeMembre;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Changement d'un membre du jury d'une soutenance d'un planning brouillon (US-76, BF-19), par le
 * responsable de la filière ou l'administrateur, sans tout régénérer.
 *
 * <p>Règles provisoires (H-24, choix de l'étudiant, à confirmer auprès de l'INSTA) : un membre n'est
 * remplacé que par un juré autorisé actif de la filière ; l'encadrant interne ne se remplace jamais ;
 * l'examinateur qui remplace un encadrant externe se remplace comme les autres ; le président, le
 * rapporteur et l'examinateur peuvent échanger leurs rôles.
 *
 * <p>Seule la personne qui entre est contrôlée, avec les données du moment, puis le vérificateur des
 * contraintes dures ne refuse que les violations nouvelles : si deux membres ne conviennent plus, on
 * les remplace l'un après l'autre. Un échange garde les mêmes personnes à la même heure : il ne crée
 * aucune violation et ne corrige pas non plus celles d'un des deux membres (sorti de la liste,
 * devenu indisponible) ; le choix le signale. Verrou, version et pénalités : {@link AjustementsPlanning}.
 */
@Service
@Transactional
public class RemplacementJureService {

    /** Le vérificateur nomme le rôle du membre hors liste : un échange déplace ce nom sans rien changer. */
    private static final Pattern ROLE_HORS_LISTE = Pattern.compile("^Le [A-Z_]+ n'est pas dans la liste");
    private static final UnaryOperator<String> SANS_ROLE = v -> ROLE_HORS_LISTE.matcher(v)
            .replaceFirst("Un membre n'est pas dans la liste");

    private final AjustementsPlanning ajustements;
    private final UtilisateurRepository utilisateurs;

    public RemplacementJureService(AjustementsPlanning ajustements, UtilisateurRepository utilisateurs) {
        this.ajustements = ajustements;
        this.utilisateurs = utilisateurs;
    }

    /**
     * Le rôle demandé, lu dans l'adresse : un rôle inconnu ou l'encadrant donnent une erreur 400 avec
     * un message lisible.
     */
    public static RoleJury role(String role) {
        RoleJury lu;
        try {
            lu = RoleJury.valueOf(role);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rôle de jury inconnu : « " + role
                    + " ». Rôles possibles : PRESIDENT, RAPPORTEUR, EXAMINATEUR.");
        }
        if (lu == RoleJury.ENCADRANT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "L'encadrant interne siège d'office dans le jury de son projet : il ne se remplace pas.");
        }
        return lu;
    }

    /** Les personnes proposées pour ce rôle : possibles, échanges et refus, avec leur raison. */
    @Transactional(readOnly = true)
    public ChoixJury choix(Long utilisateurId, Long planningId, Long soutenanceId, RoleJury role) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Soutenance soutenance = soutenance(ctx.planning(), soutenanceId);
        MembreJury membre = membre(soutenance, role);
        Map<Long, Integer> jurys = jurys(ctx.planning());

        Map<Long, Utilisateur> personnes = new LinkedHashMap<>();
        soutenance.getMembres().stream().filter(m -> m.getRole() != RoleJury.ENCADRANT)
                .forEach(m -> personnes.put(m.getUtilisateur().getId(), m.getUtilisateur()));
        ctx.jures().forEach(u -> personnes.putIfAbsent(u.getId(), u));

        List<ChoixJure> choix = new ArrayList<>();
        for (Utilisateur u : personnes.values()) {
            int n = jurys.getOrDefault(u.getId(), 0);
            Optional<MembreJury> deja = membreDe(soutenance, u);
            if (deja.isPresent() && deja.get() == membre) {
                choix.add(new ChoixJure(u.getId(), PlanningDtos.nom(u), n, true, false, null, null));
            } else if (deja.isPresent() && deja.get().getRole() == RoleJury.ENCADRANT) {
                choix.add(new ChoixJure(u.getId(), PlanningDtos.nom(u), n, false, false, null,
                        encadrantDOffice(u)));
            } else if (deja.isPresent()) {
                String probleme = ctx.controle().raisonEntrant(soutenance, u, deja.get().getRole());
                choix.add(new ChoixJure(u.getId(), PlanningDtos.nom(u), n, false, true, deja.get().getRole(),
                        probleme == null ? null : probleme + " L'échange ne corrige pas ce point."));
            } else {
                String raison = ctx.controle().raisonEntrant(soutenance, u, role);
                choix.add(new ChoixJure(u.getId(), PlanningDtos.nom(u), n, false, raison == null, null, raison));
            }
        }
        choix.sort(Comparator.comparingInt(RemplacementJureService::rang).thenComparingInt(ChoixJure::jurys)
                .thenComparing(ChoixJure::nom));
        return new ChoixJury(ctx.planning().getVersion(), soutenance.getId(), role,
                PlanningDtos.nom(membre.getUtilisateur()), choix);
    }

    /**
     * Hors transaction en production ({@code SUPPORTS}) : le verrou n'est rendu qu'une fois la
     * transaction du changement validée, comme pour la génération.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public PlanningFiliere changer(Long utilisateurId, Long planningId, Long soutenanceId, RoleJury role,
            DemandeMembre demande) {
        return ajustements.sousVerrou(utilisateurId,
                () -> appliquer(utilisateurId, planningId, soutenanceId, role, demande));
    }

    private PlanningFiliere appliquer(Long utilisateurId, Long planningId, Long soutenanceId, RoleJury role,
            DemandeMembre demande) {
        Contexte ctx = ajustements.contexte(utilisateurId, planningId);
        Planning planning = ctx.planning();
        ajustements.verifierModifiable(ctx, demande.version());
        Soutenance soutenance = soutenance(planning, soutenanceId);
        MembreJury membre = membre(soutenance, role);
        Utilisateur sortant = membre.getUtilisateur();
        Utilisateur entrant = utilisateurs.findById(demande.utilisateurId())
                .orElseThrow(() -> conflit("Cette personne n'existe plus" + AjustementsPlanning.RECHARGE));
        if (entrant.getId().equals(sortant.getId())) {
            // Le même juré reposé : rien ne change, ni trace ni nouvelle version.
            return ajustements.vue(ctx, utilisateurId);
        }
        ResultatPlanning avant = AjustementsPlanning.resultat(planning);
        Optional<MembreJury> autre = membreDe(soutenance, entrant);
        if (autre.isPresent()) {
            return echanger(ctx, soutenance, membre, autre.get(), avant, utilisateurId);
        }
        if (!ctx.controle().autorise(entrant)) {
            throw conflit(PlanningDtos.nom(entrant) + " n'est pas dans les jurés autorisés actifs de "
                    + ctx.filiere().getCode() + ".");
        }
        String raison = ctx.controle().raisonEntrant(soutenance, entrant, role);
        if (raison != null) {
            throw conflit(raison);
        }
        Map<RoleJury, Personne> jury = jury(avant, soutenance);
        jury.put(role, personne(entrant));
        ResultatPlanning apres = avecJury(avant, soutenance.getProjet().getId(), jury);
        ajustements.refuserNouvellesViolations(ctx, avant, apres, UnaryOperator.identity(), "Remplacement refusé");

        Utilisateur auteur = ajustements.utilisateur(utilisateurId);
        ajustements.nouvelleVersion(planning);
        planning.ajouter(AjustementSoutenance.remplacement(planning, soutenance, role, sortant, entrant, auteur));
        membre.remplacer(entrant);
        return ajustements.terminer(ctx, apres, utilisateurId);
    }

    private PlanningFiliere echanger(Contexte ctx, Soutenance soutenance, MembreJury membre, MembreJury autre,
            ResultatPlanning avant, Long utilisateurId) {
        Utilisateur sortant = membre.getUtilisateur();
        Utilisateur entrant = autre.getUtilisateur();
        RoleJury role = membre.getRole();
        RoleJury roleEchange = autre.getRole();
        if (roleEchange == RoleJury.ENCADRANT) {
            throw conflit(encadrantDOffice(entrant));
        }
        Map<RoleJury, Personne> jury = jury(avant, soutenance);
        jury.put(role, personne(entrant));
        jury.put(roleEchange, personne(sortant));
        ResultatPlanning apres = avecJury(avant, soutenance.getProjet().getId(), jury);
        ajustements.refuserNouvellesViolations(ctx, avant, apres, SANS_ROLE, "Échange refusé");

        Planning planning = ctx.planning();
        Utilisateur auteur = ajustements.utilisateur(utilisateurId);
        ajustements.nouvelleVersion(planning);
        planning.ajouter(AjustementSoutenance.echange(planning, soutenance, role, sortant, roleEchange, entrant,
                auteur));
        // Un rôle et une personne ne figurent qu'une fois par jury (contraintes d'unicité) : les deux
        // membres sont retirés et écrits en base avant d'être recréés avec les rôles échangés.
        soutenance.retirerMembre(membre);
        soutenance.retirerMembre(autre);
        ajustements.ecrireEnBase();
        soutenance.ajouterMembre(entrant, role);
        soutenance.ajouterMembre(sortant, roleEchange);
        return ajustements.terminer(ctx, apres, utilisateurId);
    }

    private static MembreJury membre(Soutenance soutenance, RoleJury role) {
        return soutenance.getMembres().stream().filter(m -> m.getRole() == role).findFirst()
                .orElseThrow(() -> conflit(role == RoleJury.EXAMINATEUR
                        ? "Ce jury n'a pas d'examinateur : l'encadrant du projet est de l'INSTA."
                        : "Ce jury n'a pas de " + ControleAjustement.libelle(role) + "."));
    }

    private static Optional<MembreJury> membreDe(Soutenance soutenance, Utilisateur u) {
        return soutenance.getMembres().stream().filter(m -> m.getUtilisateur().getId().equals(u.getId()))
                .findFirst();
    }

    private static String encadrantDOffice(Utilisateur u) {
        return PlanningDtos.nom(u) + " encadre ce projet et siège d'office comme encadrant : son rôle ne change"
                + " pas.";
    }

    /** Nombre de jurys où chaque personne siège dans ce planning, tous rôles confondus. */
    private static Map<Long, Integer> jurys(Planning planning) {
        Map<Long, Integer> jurys = new HashMap<>();
        planning.getSoutenances().forEach(s -> s.getMembres()
                .forEach(m -> jurys.merge(m.getUtilisateur().getId(), 1, Integer::sum)));
        return jurys;
    }

    /** Le membre actuel, puis les échanges, puis les possibles, puis les refus. */
    private static int rang(ChoixJure c) {
        if (c.actuel()) {
            return 0;
        }
        if (c.echange() != null) {
            return 1;
        }
        return c.possible() ? 2 : 3;
    }

    private static Map<RoleJury, Personne> jury(ResultatPlanning resultat, Soutenance soutenance) {
        long projet = soutenance.getProjet().getId();
        return new EnumMap<>(resultat.placements().stream().filter(p -> p.projetId() == projet).findFirst()
                .orElseThrow().jury());
    }

    private static Personne personne(Utilisateur u) {
        return new Personne(u.getId(), PlanningDtos.nom(u));
    }

    static ResultatPlanning avecJury(ResultatPlanning resultat, long projetId, Map<RoleJury, Personne> jury) {
        List<Placement> placements = resultat.placements().stream()
                .map(p -> p.projetId() == projetId ? new Placement(projetId, p.creneauId(), p.salleId(), jury) : p)
                .toList();
        return new ResultatPlanning(placements, resultat.nonPlaces(), resultat.dureeMs());
    }
}
