package td.insta.pfe.soutenance;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlanning;
import td.insta.pfe.soutenance.PlanningDtos.NonPlaceeVue;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.PlanningDtos.PlanningVue;
import td.insta.pfe.soutenance.PlanningDtos.Plannings;
import td.insta.pfe.soutenance.PlanningDtos.ProjetVue;
import td.insta.pfe.soutenance.PlanningDtos.SoutenanceVue;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.NonPlace;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Génération du planning des soutenances d'une filière (US-41, BF-18), par son responsable ou
 * l'administrateur (diagramme de séquence 05) : le service construit le problème, l'algorithme le
 * résout, le résultat est enregistré comme brouillon.
 */
@Service
@Transactional
public class PlanningService {

    private final PlanningRepository plannings;
    private final SoutenanceRepository soutenances;
    private final PeriodeSoutenanceRepository periodes;
    private final CreneauRepository creneaux;
    private final SalleRepository salles;
    private final DisponibiliteRepository disponibilites;
    private final ProjetRepository projets;
    private final UtilisateurRepository utilisateurs;
    private final AnneeUniversitaireRepository annees;
    private final PerimetreFilieres perimetre;
    private final AlgorithmeGlouton glouton;

    public PlanningService(PlanningRepository plannings, SoutenanceRepository soutenances,
            PeriodeSoutenanceRepository periodes, CreneauRepository creneaux, SalleRepository salles,
            DisponibiliteRepository disponibilites, ProjetRepository projets, UtilisateurRepository utilisateurs,
            AnneeUniversitaireRepository annees, PerimetreFilieres perimetre, AlgorithmeGlouton glouton) {
        this.plannings = plannings;
        this.soutenances = soutenances;
        this.periodes = periodes;
        this.creneaux = creneaux;
        this.salles = salles;
        this.disponibilites = disponibilites;
        this.projets = projets;
        this.utilisateurs = utilisateurs;
        this.annees = annees;
        this.perimetre = perimetre;
        this.glouton = glouton;
    }

    @Transactional(readOnly = true)
    public Plannings plannings(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        return new Plannings(annee.getLibelle(), sallesActives().size(),
                perimetre.de(utilisateurId).stream().map(f -> vue(f, annee)).toList());
    }

    public PlanningFiliere generer(Long utilisateurId, DemandePlanning demande) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, demande.filiereId());
        List<Creneau> creneauxFiliere = creneauxDe(filiere, annee);
        if (creneauxFiliere.isEmpty()) {
            throw conflit("Définissez d'abord la période des soutenances de " + filiere.getCode()
                    + " : elle n'a encore aucun créneau.");
        }
        List<Projet> aPlacer = projetsDe(filiere, annee);
        if (aPlacer.isEmpty()) {
            throw conflit("La filière " + filiere.getCode() + " n'a aucun projet à soutenir cette année.");
        }
        List<Salle> sallesActives = sallesActives();
        if (sallesActives.isEmpty()) {
            throw conflit("Aucune salle n'est active : ajoutez ou réactivez une salle sur la page « Salles ».");
        }
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        plannings.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId()).ifPresent(existant -> {
            if (!demande.remplacer()) {
                throw conflit("La filière " + filiere.getCode()
                        + " a déjà un planning brouillon : confirmez pour le remplacer.");
            }
            plannings.delete(existant);
            plannings.flush();
        });

        List<Utilisateur> jures = utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(
                List.of(Role.ENSEIGNANT, Role.RESPONSABLE));
        ProblemePlanning probleme = probleme(filiere, annee, aPlacer, creneauxFiliere, sallesActives, jures);
        ResultatPlanning resultat = glouton.resoudre(probleme);

        enregistrer(new Planning(filiere, annee, demande.algorithme(), resultat.dureeMs(), auteur), resultat,
                aPlacer, creneauxFiliere, sallesActives, jures);
        return vue(filiere, annee);
    }

    private ProblemePlanning probleme(Filiere filiere, AnneeUniversitaire annee, List<Projet> aPlacer,
            List<Creneau> creneauxFiliere, List<Salle> sallesActives, List<Utilisateur> jures) {
        Map<Long, List<Plage>> dispos = disponibilites.findByAnneeId(annee.getId()).stream()
                .collect(Collectors.groupingBy(d -> d.getUtilisateur().getId(),
                        Collectors.mapping(Disponibilite::plage, Collectors.toList())));
        List<Occupation> occupations = soutenances.desAutresFilieres(annee.getId(), filiere.getId()).stream()
                .map(s -> new Occupation(s.getCreneau().plage(), s.getSalle().getId(), s.getMembres().stream()
                        .map(m -> m.getUtilisateur().getId()).collect(Collectors.toSet())))
                .toList();
        return new ProblemePlanning(
                aPlacer.stream().map(p -> new ProjetAPlacer(p.getId(), personne(p.getEncadrant()),
                        p.getEncadrant().getRole() != Role.ENCADRANT_EXTERNE)).toList(),
                creneauxFiliere.stream().map(c -> new CreneauPlanning(c.getId(), c.plage())).toList(),
                sallesActives.stream().map(s -> new SallePlanning(s.getId(), s.getNom())).toList(),
                jures.stream().map(PlanningService::personne).toList(), dispos, occupations);
    }

    private void enregistrer(Planning planning, ResultatPlanning resultat, List<Projet> aPlacer,
            List<Creneau> creneauxFiliere, List<Salle> sallesActives, List<Utilisateur> jures) {
        Map<Long, Projet> parProjet = aPlacer.stream().collect(Collectors.toMap(Projet::getId, Function.identity()));
        Map<Long, Creneau> parCreneau = creneauxFiliere.stream()
                .collect(Collectors.toMap(Creneau::getId, Function.identity()));
        Map<Long, Salle> parSalle = sallesActives.stream().collect(Collectors.toMap(Salle::getId, Function.identity()));
        Map<Long, Utilisateur> parPersonne = jures.stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        aPlacer.forEach(p -> parPersonne.putIfAbsent(p.getEncadrant().getId(), p.getEncadrant()));

        for (Placement p : resultat.placements()) {
            Soutenance s = new Soutenance(planning, parProjet.get(p.projetId()), parCreneau.get(p.creneauId()),
                    parSalle.get(p.salleId()));
            p.jury().forEach((role, personne) -> s.ajouterMembre(parPersonne.get(personne.id()), role));
            planning.ajouter(s);
        }
        for (NonPlace n : resultat.nonPlaces()) {
            planning.ajouter(new SoutenanceNonPlacee(planning, parProjet.get(n.projetId()), n.motif()));
        }
        plannings.saveAndFlush(planning);
    }

    private PlanningFiliere vue(Filiere filiere, AnneeUniversitaire annee) {
        PlanningVue planning = plannings.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .map(PlanningService::vue).orElse(null);
        return new PlanningFiliere(filiere.getId(), filiere.getCode(), filiere.getNom(),
                creneauxDe(filiere, annee).size(), projetsDe(filiere, annee).size(), planning);
    }

    private static PlanningVue vue(Planning p) {
        List<SoutenanceVue> liste = p.getSoutenances().stream().map(SoutenanceVue::de)
                .sorted(Comparator.comparing(SoutenanceVue::date).thenComparing(SoutenanceVue::heureDebut)
                        .thenComparing(SoutenanceVue::salle))
                .toList();
        return new PlanningVue(p.getAlgorithme(), PlanningDtos.nom(p.getAuteur()), p.getDateGeneration(),
                p.getDureeMs(), liste, p.getNonPlacees().stream()
                        .map(n -> new NonPlaceeVue(ProjetVue.de(n.getProjet()), n.getMotif())).toList());
    }

    private List<Creneau> creneauxDe(Filiere filiere, AnneeUniversitaire annee) {
        return periodes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .map(p -> creneaux.findByPeriodeIdInOrderByDateAscHeureDebutAsc(Set.of(p.getId())))
                .orElse(List.of());
    }

    /** Projets de la filière pour l'année, sauf les projets abandonnés. */
    private List<Projet> projetsDe(Filiere filiere, AnneeUniversitaire annee) {
        return projets.deLaFiliere(filiere.getId(), annee.getId()).stream()
                .filter(p -> p.getEtat() != EtatProjet.ABANDONNE).sorted(Comparator.comparing(Projet::getId))
                .toList();
    }

    private List<Salle> sallesActives() {
        return salles.findAllByOrderByNomAsc().stream().filter(Salle::isActif).toList();
    }

    private static Personne personne(Utilisateur u) {
        return new Personne(u.getId(), PlanningDtos.nom(u));
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit("Aucune année universitaire n'est active."));
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
