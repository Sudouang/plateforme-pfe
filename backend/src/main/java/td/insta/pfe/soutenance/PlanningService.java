package td.insta.pfe.soutenance;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.profil.SpecialiteRepository;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.soutenance.DiagnosticNonPlacees.Constat;
import td.insta.pfe.soutenance.PlanningDtos.AjustementVue;
import td.insta.pfe.soutenance.PlanningDtos.MembreVue;
import td.insta.pfe.soutenance.PlanningDtos.CreneauVue;
import td.insta.pfe.soutenance.PlanningDtos.DemandePlanning;
import td.insta.pfe.soutenance.PlanningDtos.NonPlaceeVue;
import td.insta.pfe.soutenance.PlanningDtos.PlanningFiliere;
import td.insta.pfe.soutenance.PlanningDtos.PlanningVue;
import td.insta.pfe.soutenance.PlanningDtos.Plannings;
import td.insta.pfe.soutenance.PlanningDtos.ProjetVue;
import td.insta.pfe.soutenance.PlanningDtos.PublicationVue;
import td.insta.pfe.soutenance.PlanningDtos.Qualite;
import td.insta.pfe.soutenance.PlanningDtos.SalleVue;
import td.insta.pfe.soutenance.PlanningDtos.SoutenanceVue;
import td.insta.pfe.soutenance.ProblemePlanning.CreneauPlanning;
import td.insta.pfe.soutenance.ProblemePlanning.Occupation;
import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.soutenance.ProblemePlanning.Preferences;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ProblemePlanning.SallePlanning;
import td.insta.pfe.soutenance.ResultatPlanning.Placement;
import td.insta.pfe.soutenance.VerrouPlanning.Calcul;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Génération du planning des soutenances d'une filière (US-41, BF-18), par son responsable ou
 * l'administrateur (diagramme de séquence 05) : le service construit le problème, l'algorithme le
 * résout, le résultat est enregistré comme brouillon.
 *
 * <p>US-42 : la génération se fait en trois temps, pour ne pas garder une transaction ouverte
 * pendant le calcul (jusqu'à 25 s avec Timefold) : lecture du problème, calcul hors transaction,
 * puis enregistrement après avoir vérifié que la période, les projets et les salles n'ont pas changé
 * entre-temps. Un seul calcul à la fois, quel que soit l'algorithme ({@link VerrouPlanning}).
 *
 * <p>US-43 : après le calcul, quel que soit l'algorithme, {@link DiagnosticNonPlacees} établit sur
 * le planning final pourquoi chaque soutenance non placée l'est.
 *
 * <p>US-75 : les jurés candidats sont les jurés autorisés de la filière encore actifs (H-21, choix
 * provisoire de l'étudiant, à confirmer auprès de l'INSTA) ; sans liste enregistrée, la génération
 * est refusée.
 */
@Service
@Transactional
public class PlanningService {

    private static final Logger JOURNAL = LoggerFactory.getLogger(PlanningService.class);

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
    private final SolveurTimefold timefold;
    private final SpecialiteRepository specialites;
    private final VerrouPlanning verrou;
    private final JuresAutorisesService juresAutorises;
    private final DiagnosticNonPlacees diagnostic;
    private final EnvoisFiliere envoisFiliere;
    private final RetraitPublicationRepository retraitsPublication;
    private final TransactionTemplate transaction;

    public PlanningService(PlanningRepository plannings, SoutenanceRepository soutenances,
            PeriodeSoutenanceRepository periodes, CreneauRepository creneaux, SalleRepository salles,
            DisponibiliteRepository disponibilites, ProjetRepository projets, UtilisateurRepository utilisateurs,
            AnneeUniversitaireRepository annees, PerimetreFilieres perimetre, AlgorithmeGlouton glouton,
            SolveurTimefold timefold, SpecialiteRepository specialites, VerrouPlanning verrou,
            JuresAutorisesService juresAutorises, DiagnosticNonPlacees diagnostic, EnvoisFiliere envoisFiliere,
            RetraitPublicationRepository retraitsPublication, PlatformTransactionManager transactions) {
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
        this.timefold = timefold;
        this.specialites = specialites;
        this.verrou = verrou;
        this.juresAutorises = juresAutorises;
        this.diagnostic = diagnostic;
        this.envoisFiliere = envoisFiliere;
        this.retraitsPublication = retraitsPublication;
        this.transaction = new TransactionTemplate(transactions);
    }

    @Transactional(readOnly = true)
    public Plannings plannings(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        List<Filiere> siennes = perimetre.de(utilisateurId);
        Optional<Calcul> calcul = verrou.enCours();
        String visible = calcul.filter(c -> siennes.stream().anyMatch(f -> f.getId().equals(c.filiereId())))
                .map(Calcul::code).orElse(null);
        return new Plannings(annee.getLibelle(), sallesActives().size(),
                siennes.stream().map(f -> vue(f, annee, utilisateurId)).toList(), calcul.isPresent(), visible);
    }

    /** Ce que la lecture prépare pour le calcul, puis pour vérifier que rien n'a changé. */
    private record Preparation(Long filiereId, Long anneeId, ProblemePlanning probleme, Set<Long> creneaux,
            Set<Long> projets, Set<Long> salles) {
    }

    /**
     * Hors transaction en production ({@code SUPPORTS}) : chaque temps ouvre la sienne. Dans les tests,
     * qui tournent dans une transaction, tout s'y déroule.
     */
    @Transactional(propagation = Propagation.SUPPORTS)
    public PlanningFiliere generer(Long utilisateurId, DemandePlanning demande) {
        long debut = System.nanoTime();
        Filiere filiere = transaction.execute(t -> perimetre.filiere(utilisateurId, demande.filiereId()));
        Calcul calcul = new Calcul(filiere.getId(), filiere.getCode());
        if (!verrou.prendre(calcul)) {
            throw conflit(messageCalculEnCours(utilisateurId));
        }
        try {
            Preparation preparation = transaction.execute(t -> preparer(utilisateurId, filiere.getId(), demande));
            long lu = System.nanoTime();
            ResultatPlanning resultat = demande.algorithme() == Algorithme.TIMEFOLD
                    ? timefold.resoudreDepuis(preparation.probleme(), debut)
                    : glouton.resoudre(preparation.probleme());
            long calcule = System.nanoTime();
            List<Constat> constats = diagnostic.diagnostiquer(preparation.probleme(), resultat);
            long diagnostique = System.nanoTime();
            PlanningFiliere vue = transaction.execute(t -> enregistrer(utilisateurId, demande, preparation,
                    resultat, constats, debut));
            JOURNAL.info("Planning de {} ({}) : lecture {} ms, calcul {} ms, diagnostic de {} non placée(s) {} ms, "
                    + "enregistrement {} ms.", filiere.getCode(), demande.algorithme(), (lu - debut) / 1_000_000,
                    (calcule - lu) / 1_000_000, constats.size(), (diagnostique - calcule) / 1_000_000,
                    (System.nanoTime() - diagnostique) / 1_000_000);
            return vue;
        } finally {
            verrou.rendre(calcul);
        }
    }

    String messageCalculEnCours(Long utilisateurId) {
        return verrou.enCours()
                .filter(c -> perimetre.de(utilisateurId).stream().anyMatch(f -> f.getId().equals(c.filiereId())))
                .map(c -> "Un calcul de planning est déjà en cours pour la filière " + c.code()
                        + " : attendez qu'il se termine (moins de 30 s).")
                .orElse("Un autre calcul de planning est en cours : attendez qu'il se termine (moins de 30 s).");
    }

    private Preparation preparer(Long utilisateurId, Long filiereId, DemandePlanning demande) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        envoisFiliere.refuserPendantAvisDeRetrait(filiere.getId(), annee.getId(), filiere.getCode(),
                "pour générer à nouveau");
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
        List<Utilisateur> jures = juresAutorises.juresActifs(filiere.getId(), annee.getId())
                .orElseThrow(() -> conflit("Enregistrez d'abord la liste des jurés autorisés de " + filiere.getCode()
                        + " (bouton « Jurés autorisés ») : la génération en a besoin."));
        Optional<Planning> existant = plannings.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId());
        if (existant.filter(Planning::estPublie).isPresent()) {
            throw conflit("Le planning de " + filiere.getCode() + " est publié : il ne se génère plus à nouveau. "
                    + "Pour corriger un imprévu, retirez d'abord sa publication.");
        }
        if (!demande.remplacer() && existant.isPresent()) {
            throw dejaUnPlanning(filiere, existant.get());
        }
        return new Preparation(filiere.getId(), annee.getId(),
                probleme(filiere, annee, aPlacer, creneauxFiliere, sallesActives, jures), ids(creneauxFiliere,
                        Creneau::getId), ids(aPlacer, Projet::getId), ids(sallesActives, Salle::getId));
    }

    private PlanningFiliere enregistrer(Long utilisateurId, DemandePlanning demande, Preparation preparation,
            ResultatPlanning resultat, List<Constat> constats, long debut) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, preparation.filiereId());
        List<Creneau> creneauxFiliere = creneauxDe(filiere, annee);
        List<Projet> aPlacer = projetsDe(filiere, annee);
        List<Salle> sallesActives = sallesActives();
        if (!annee.getId().equals(preparation.anneeId()) || !ids(creneauxFiliere, Creneau::getId)
                .equals(preparation.creneaux()) || !ids(aPlacer, Projet::getId).equals(preparation.projets())
                || !ids(sallesActives, Salle::getId).containsAll(preparation.salles())) {
            throw conflit("La période, les projets ou les salles de " + filiere.getCode()
                    + " ont changé pendant le calcul : relancez la génération.");
        }
        List<Utilisateur> jures = juresAutorises.juresActifs(filiere.getId(), annee.getId()).orElse(List.of());
        if (personnesOntChange(preparation.probleme(), aPlacer, jures, annee)) {
            throw conflit("Les jurés autorisés, les encadrants ou les disponibilités ont changé pendant le calcul de "
                    + filiere.getCode() + " : relancez la génération.");
        }
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        envoisFiliere.refuserPendantAvisDeRetrait(filiere.getId(), annee.getId(), filiere.getCode(),
                "pour générer à nouveau");
        plannings.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId()).ifPresent(existant -> {
            if (existant.estPublie()) {
                throw conflit("Le planning de " + filiere.getCode() + " a été publié pendant le calcul : il ne se "
                        + "génère plus à nouveau.");
            }
            if (!demande.remplacer()) {
                throw dejaUnPlanning(filiere, existant);
            }
            plannings.delete(existant);
            plannings.flush();
        });
        Planning planning = new Planning(filiere, annee, demande.algorithme(), resultat.dureeMs(), auteur);
        ScoreSouple.Penalites penalites = ScoreSouple.calculer(preparation.probleme(), resultat);
        planning.noter(penalites, penalites.total(timefold.poids()));
        enregistrer(planning, resultat, constats, aPlacer, creneauxFiliere, sallesActives, jures);
        planning.terminer((System.nanoTime() - debut) / 1_000_000);
        plannings.flush();
        return vue(filiere, annee, utilisateurId);
    }

    /**
     * Jurés autorisés actifs, encadrants des projets et disponibilités, comparés à ceux qui ont servi
     * au calcul : un enseignant désactivé ou retiré de la liste, ou une disponibilité supprimée
     * entre-temps rendrait le jury faux.
     */
    private boolean personnesOntChange(ProblemePlanning calcule, List<Projet> aPlacer, List<Utilisateur> jures,
            AnneeUniversitaire annee) {
        Set<Long> juresCalcul = calcule.jures().stream().map(Personne::id).collect(Collectors.toSet());
        Map<Long, Long> encadrantsCalcul = calcule.projets().stream()
                .collect(Collectors.toMap(ProjetAPlacer::id, p -> p.encadrant().id()));
        Map<Long, Long> encadrants = aPlacer.stream()
                .collect(Collectors.toMap(Projet::getId, p -> p.getEncadrant().getId()));
        return !ids(jures, Utilisateur::getId).equals(juresCalcul) || !encadrants.equals(encadrantsCalcul)
                || !enEnsembles(dispos(annee)).equals(enEnsembles(calcule.disponibilites()));
    }

    Map<Long, List<Plage>> dispos(AnneeUniversitaire annee) {
        return disponibilites.findByAnneeId(annee.getId()).stream()
                .collect(Collectors.groupingBy(d -> d.getUtilisateur().getId(),
                        Collectors.mapping(Disponibilite::plage, Collectors.toList())));
    }

    private static Map<Long, Set<Plage>> enEnsembles(Map<Long, List<Plage>> plages) {
        return plages.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> Set.copyOf(e.getValue())));
    }

    private static <T> Set<Long> ids(List<T> liste, Function<T, Long> id) {
        return liste.stream().map(id).collect(Collectors.toCollection(HashSet::new));
    }

    /** US-44 : générer à nouveau efface les ajustements manuels ; l'avertissement les compte (H-23). */
    private static ResponseStatusException dejaUnPlanning(Filiere filiere, Planning existant) {
        int n = existant.getAjustements().size();
        String perdus = n == 0 ? "" : n == 1 ? " L'ajustement fait à la main sera perdu."
                : " Les " + n + " ajustements faits à la main seront perdus.";
        return conflit("La filière " + filiere.getCode() + " a déjà un planning brouillon : confirmez pour le remplacer."
                + perdus);
    }

    ProblemePlanning probleme(Filiere filiere, AnneeUniversitaire annee, List<Projet> aPlacer,
            List<Creneau> creneauxFiliere, List<Salle> sallesActives, List<Utilisateur> jures) {
        Map<Long, List<Plage>> dispos = dispos(annee);
        List<Occupation> occupations = soutenances.desAutresFilieres(annee.getId(), filiere.getId()).stream()
                .map(s -> new Occupation(s.getCreneau().plage(), s.getSalle().getId(), s.getMembres().stream()
                        .map(m -> m.getUtilisateur().getId()).collect(Collectors.toSet())))
                .toList();
        Map<Long, Set<String>> parPersonne = specialites.findAll().stream()
                .collect(Collectors.groupingBy(sp -> sp.getUtilisateur().getId(),
                        Collectors.mapping(sp -> Textes.normaliser(sp.getLibelle()), Collectors.toSet())));
        Preferences preferences = periodes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .map(p -> new Preferences(parPersonne, p.reglages().pauseDebut(), p.reglages().pauseFin()))
                .orElse(new Preferences(parPersonne, null, null));
        return new ProblemePlanning(
                aPlacer.stream().map(p -> new ProjetAPlacer(p.getId(), personne(p.getEncadrant()),
                        p.getEncadrant().getRole() != Role.ENCADRANT_EXTERNE, p.getSujet().getDomaine())).toList(),
                creneauxFiliere.stream().map(c -> new CreneauPlanning(c.getId(), c.plage())).toList(),
                sallesActives.stream().map(s -> new SallePlanning(s.getId(), s.getNom())).toList(),
                jures.stream().map(PlanningService::personne).toList(), dispos, occupations, preferences);
    }

    private void enregistrer(Planning planning, ResultatPlanning resultat, List<Constat> constats, List<Projet> aPlacer,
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
        for (Constat c : constats) {
            planning.ajouter(new SoutenanceNonPlacee(planning, parProjet.get(c.projetId()), c));
        }
        plannings.saveAndFlush(planning);
    }

    PlanningFiliere vue(Filiere filiere, AnneeUniversitaire annee, Long utilisateurId) {
        Optional<ListeJures> liste = juresAutorises.liste(filiere.getId(), annee.getId());
        Set<Long> actifs = juresAutorises.juresActifs(filiere.getId(), annee.getId()).orElse(List.of()).stream()
                .map(Utilisateur::getId).collect(Collectors.toSet());
        PlanningVue planning = plannings.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .map(p -> vue(p, liste.filter(l -> l.modifieeApres(p.getDateGeneration())).isPresent(), actifs,
                        utilisateurId, creneauxDe(filiere, annee)))
                .orElse(null);
        return new PlanningFiliere(filiere.getId(), filiere.getCode(), filiere.getNom(),
                creneauxDe(filiere, annee).size(), projetsDe(filiere, annee).size(),
                liste.map(l -> l.getJures().size()).orElse(null), planning);
    }

    /**
     * @param aRegenerer la liste des jurés autorisés a changé depuis la génération (US-75)
     * @param actifs jurés autorisés actifs de la filière, en ce moment : les autres membres du jury,
     *        encadrants exclus, sont comptés « hors liste » (US-76)
     * @param utilisateurId l'appelant, pour lui proposer ses propres disponibilités s'il encadre une
     *        soutenance non placée (US-43)
     */
    private PlanningVue vue(Planning p, boolean aRegenerer, Set<Long> actifs, Long utilisateurId,
            List<Creneau> creneauxFiliere) {
        List<AjustementSoutenance> ajustements = p.getAjustements();
        Set<Long> deplacees = projets(ajustements, AjustementSoutenance.Type.DEPLACEMENT);
        Set<Long> juryModifie = projets(ajustements, AjustementSoutenance.Type.REMPLACEMENT_JURE,
                AjustementSoutenance.Type.ECHANGE_ROLES);
        Set<Long> placees = projets(ajustements, AjustementSoutenance.Type.PLACEMENT);
        List<SoutenanceVue> liste = p.getSoutenances().stream()
                .map(s -> SoutenanceVue.de(s, deplacees.contains(s.getProjet().getId()),
                        juryModifie.contains(s.getProjet().getId()), placees.contains(s.getProjet().getId()),
                        actifs))
                .sorted(Comparator.comparing(SoutenanceVue::date).thenComparing(SoutenanceVue::heureDebut)
                        .thenComparing(SoutenanceVue::salle))
                .toList();
        int horsListe = (int) liste.stream().flatMap(s -> s.jury().stream()).filter(MembreVue::horsListe).count();
        ScoreSouple.Penalites penalites = p.getPenalites();
        Qualite qualite = penalites == null ? null : new Qualite(penalites.equilibre(), penalites.trous(),
                penalites.specialite(), penalites.salles(), p.getScoreSouple());
        AjustementVue dernier = ajustements.isEmpty() ? null
                : new AjustementVue(PlanningDtos.nom(ajustements.getLast().getAuteur()),
                        ajustements.getLast().getDate());
        int nombreDeplacements = (int) ajustements.stream()
                .filter(a -> a.getType() == AjustementSoutenance.Type.DEPLACEMENT).count();
        int nombrePlacements = (int) ajustements.stream()
                .filter(a -> a.getType() == AjustementSoutenance.Type.PLACEMENT).count();
        return new PlanningVue(p.getAlgorithme(), PlanningDtos.nom(p.getAuteur()), p.getDateGeneration(),
                p.getDureeMs(), qualite, aRegenerer, liste, p.getNonPlacees().stream()
                        .map(n -> NonPlaceeVue.de(n, utilisateurId)).toList(),
                p.getId(), p.getVersion(), ajustements.size(), nombreDeplacements, nombrePlacements, dernier,
                creneauxFiliere.stream().map(CreneauVue::de).toList(),
                sallesDe(p).stream().map(sa -> new SalleVue(sa.getId(), sa.getNom())).toList(), horsListe,
                p.estPublie() ? new PublicationVue(PlanningDtos.nom(p.getPubliePar()), p.getPublieLe()) : null,
                (int) retraitsPublication.countByFiliereIdAndAnneeId(p.getFiliere().getId(), p.getAnnee().getId()));
    }

    private static Set<Long> projets(List<AjustementSoutenance> ajustements, AjustementSoutenance.Type... types) {
        Set<AjustementSoutenance.Type> voulus = Set.of(types);
        return ajustements.stream().filter(a -> voulus.contains(a.getType())).map(a -> a.getProjet().getId())
                .collect(Collectors.toSet());
    }

    /** Salles actives, et salles encore utilisées par le planning même si elles ont été désactivées. */
    List<Salle> sallesDe(Planning p) {
        Map<Long, Salle> salles = new LinkedHashMap<>();
        sallesActives().forEach(sa -> salles.put(sa.getId(), sa));
        p.getSoutenances().forEach(so -> salles.putIfAbsent(so.getSalle().getId(), so.getSalle()));
        return salles.values().stream().sorted(Comparator.comparing(Salle::getNom)).toList();
    }

    List<Creneau> creneauxDe(Filiere filiere, AnneeUniversitaire annee) {
        return periodes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .map(p -> creneaux.findByPeriodeIdInOrderByDateAscHeureDebutAsc(Set.of(p.getId())))
                .orElse(List.of());
    }

    /** Projets de la filière pour l'année, sauf les projets abandonnés. */
    List<Projet> projetsDe(Filiere filiere, AnneeUniversitaire annee) {
        return projets.deLaFiliere(filiere.getId(), annee.getId()).stream()
                .filter(p -> p.getEtat() != EtatProjet.ABANDONNE).sorted(Comparator.comparing(Projet::getId))
                .toList();
    }

    List<Salle> sallesActives() {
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
