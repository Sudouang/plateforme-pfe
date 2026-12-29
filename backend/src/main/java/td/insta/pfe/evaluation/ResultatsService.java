package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.CritereVue;
import td.insta.pfe.evaluation.ResultatsDtos.AnneeLue;
import td.insta.pfe.evaluation.ResultatsDtos.AnnulationVue;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatJure;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;
import td.insta.pfe.evaluation.ResultatsDtos.Resultats;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatsFiliere;
import td.insta.pfe.evaluation.ResultatsDtos.ValidationVue;
import td.insta.pfe.soutenance.MembreJury;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.PlanningRepository;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.soutenance.SoutenanceRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Avancement de la notation et note finale de chaque soutenance publiée (US-51), pour l'année active ou,
 * en lecture seule, pour une année passée (US-54). La note est recalculée à chaque lecture tant que les notes restent modifiables ; une fois validée (US-52),
 * c'est celle enregistrée qui est lue. Un juré absent laisse la soutenance sans note finale (H-37).
 *
 * <p>Le responsable de la filière et l'administrateur voient le détail par juré une fois tout noté (H-38).
 * S'ils siègent eux-mêmes, les notes des autres ne leur sont jamais envoyées : ils pourraient sinon
 * changer les leurs après les avoir lues, même après la validation, puisqu'elle peut être annulée. Seule la
 * publication, qui ne s'annule pas, leur ouvre le détail.
 */
@Service
@Transactional(readOnly = true)
public class ResultatsService {

    private static final Comparator<ResultatSoutenance> ORDRE = Comparator.comparing(ResultatSoutenance::date)
            .thenComparing(ResultatSoutenance::heureDebut).thenComparing(ResultatSoutenance::salle)
            .thenComparing(ResultatSoutenance::id);

    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final PlanningRepository plannings;
    private final GrilleEvaluationRepository grilles;
    private final NoteRepository notes;
    private final ValidationNotesRepository validations;
    private final SoutenanceRepository soutenances;
    private final UtilisateurRepository utilisateurs;
    private final Clock horloge;

    public ResultatsService(PerimetreFilieres perimetre, AnneeUniversitaireRepository annees,
            PlanningRepository plannings, GrilleEvaluationRepository grilles, NoteRepository notes,
            ValidationNotesRepository validations, SoutenanceRepository soutenances,
            UtilisateurRepository utilisateurs, Clock horloge) {
        this.perimetre = perimetre;
        this.annees = annees;
        this.plannings = plannings;
        this.grilles = grilles;
        this.notes = notes;
        this.validations = validations;
        this.soutenances = soutenances;
        this.utilisateurs = utilisateurs;
        this.horloge = horloge;
    }

    /**
     * Une seule requête par sorte de données, pour toutes les filières de l'utilisateur. Une année qui n'a
     * pas commencé n'est proposée que si elle est active.
     *
     * @param anneeId {@code null} pour l'année active ; sans année active, seul le choix est renvoyé
     */
    public Resultats resultats(Long utilisateurId, Long anneeId) {
        List<Filiere> filieres = perimetre.de(utilisateurId);
        LocalDate aujourdhui = LocalDate.ofInstant(horloge.instant(), Fuseau.TCHAD);
        List<AnneeUniversitaire> lisibles = annees.findAllByOrderByDateDebutDesc().stream()
                .filter(a -> a.isActive() || !a.getDateDebut().isAfter(aujourdhui)).toList();
        List<AnneeLue> choix = lisibles.stream().map(AnneeLue::de).toList();
        AnneeUniversitaire annee = lisibles.stream()
                .filter(a -> anneeId == null ? a.isActive() : a.getId().equals(anneeId)).findFirst().orElse(null);
        if (annee == null) {
            if (anneeId != null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Année universitaire introuvable.");
            }
            return new Resultats(null, choix, List.of());
        }
        List<Long> filiereIds = filieres.stream().map(Filiere::getId).toList();
        Map<Long, Planning> publies = plannings
                .findByAnneeIdAndFiliereIdInAndPublieLeIsNotNull(annee.getId(), filiereIds).stream()
                .collect(Collectors.toMap(p -> p.getFiliere().getId(), Function.identity()));
        Map<Long, GrilleEvaluation> parFiliere = grilles.findByAnneeIdAndFiliereIdIn(annee.getId(), filiereIds)
                .stream().collect(Collectors.toMap(g -> g.getFiliere().getId(), Function.identity()));
        Lecture lecture = lecture(utilisateurId, publies.values());
        return new Resultats(AnneeLue.de(annee), choix, filieres.stream()
                .map(f -> lecture.filiere(f, publies.get(f.getId()), parFiliere.get(f.getId()))).toList());
    }

    /** Une soutenance d'une filière de l'utilisateur ; la même réponse si elle est inconnue ou ailleurs. */
    Soutenance soutenance(Long utilisateurId, Long soutenanceId) {
        List<Long> filieres = perimetre.de(utilisateurId).stream().map(Filiere::getId).toList();
        return soutenances.findById(soutenanceId)
                .filter(s -> filieres.contains(s.getPlanning().getFiliere().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Cette soutenance n'existe pas, ou elle n'est pas dans vos filières."));
    }

    /** Les résultats d'un planning publié, dans l'ordre de la page. */
    List<ResultatSoutenance> duPlanning(Long utilisateurId, Planning planning) {
        Filiere filiere = planning.getFiliere();
        return lecture(utilisateurId, List.of(planning)).filiere(filiere, planning,
                grilles.findByFiliereIdAndAnneeId(filiere.getId(), planning.getAnnee().getId()).orElse(null))
                .soutenances();
    }

    /** Le résultat d'une seule soutenance publiée, tel que la page l'affiche : le procès-verbal en reprend la note. */
    ResultatSoutenance resultat(Long utilisateurId, Soutenance soutenance) {
        Planning planning = soutenance.getPlanning();
        List<Critere> criteres = grilles
                .findByAnneeIdAndFiliereIdIn(planning.getAnnee().getId(), List.of(planning.getFiliere().getId()))
                .stream().findFirst().map(GrilleEvaluation::getCriteres).orElse(List.of());
        return lecture(utilisateurId, List.of(planning)).soutenance(soutenance, criteres);
    }

    private Lecture lecture(Long utilisateurId, Collection<Planning> publies) {
        List<Long> ids = publies.stream().map(Planning::getId).toList();
        return new Lecture(utilisateurId, horloge.instant(),
                notes.desPlannings(ids).stream().collect(Collectors.groupingBy(n -> n.getMembre().getId(),
                        Collectors.toMap(n -> n.getCritere().getId(), Note::getValeur))),
                validations.desPlannings(ids).stream()
                        .collect(Collectors.groupingBy(v -> v.getSoutenance().getId())),
                utilisateurs.findByRoleInAndActifTrueOrderByNomAscPrenomAsc(List.of(Role.ADMINISTRATEUR)).stream()
                        .map(Utilisateur::getId).toList());
    }

    /**
     * Qui lit, quand, et ce qui est déjà chargé : les notes par membre du jury puis par critère, les
     * validations par soutenance et les administrateurs actifs.
     */
    private record Lecture(Long lecteurId, Instant maintenant, Map<Long, Map<Long, BigDecimal>> parMembre,
            Map<Long, List<ValidationNotes>> validations, List<Long> administrateurs) {

        ResultatsFiliere filiere(Filiere f, Planning planning, GrilleEvaluation grille) {
            List<Critere> criteres = grille == null ? List.of() : grille.getCriteres();
            List<ResultatSoutenance> soutenances = planning == null || grille == null ? List.of()
                    : planning.getSoutenances().stream().map(s -> soutenance(s, criteres)).sorted(ORDRE).toList();
            return new ResultatsFiliere(f.getId(), f.getCode(), f.getNom(), planning != null, grille != null,
                    planning == null ? 0 : planning.getNonPlacees().size(),
                    criteres.stream().map(c -> new CritereVue(c.getId(), c.getLibelle(), c.getPonderation())).toList(),
                    soutenances);
        }

        ResultatSoutenance soutenance(Soutenance s, List<Critere> criteres) {
            List<MembreJury> membres = s.getMembres().stream().sorted(Comparator.comparing(MembreJury::getRole))
                    .toList();
            List<Integer> ponderations = criteres.stream().map(Critere::getPonderation).toList();
            List<List<BigDecimal>> parJure = membres.stream().map(m -> notesDe(m, criteres)).toList();
            List<ValidationNotes> toutes = validations.getOrDefault(s.getId(), List.of());
            ValidationNotes active = toutes.stream().filter(ValidationNotes::estActive).findFirst().orElse(null);
            BigDecimal finale = active == null ? NoteFinale.calculer(ponderations, parJure) : active.getNoteFinale();
            boolean siege = membres.stream().anyMatch(this::estLecteur);
            boolean masque = siege && (active == null || active.getPublieeLe() == null);

            List<ResultatJure> jury = new ArrayList<>();
            for (int i = 0; i < membres.size(); i++) {
                MembreJury m = membres.get(i);
                // Avant la publication, celui qui siège ne reçoit que les siennes ; les autres, tout ou rien.
                boolean visibles = masque ? estLecteur(m) : finale != null;
                jury.add(jure(m, ponderations, parJure.get(i), visibles));
            }
            return new ResultatSoutenance(s.getId(), s.getProjet().getSujet().getTitre(),
                    s.getProjet().getGroupe().getMembres().stream().map(m -> nom(m.getEtudiant())).toList(),
                    s.getCreneau().getDate(), s.getCreneau().getHeureDebut(), s.getCreneau().getHeureFin(),
                    s.getSalle().getNom(), s.estCommencee(maintenant), siege,
                    jury.stream().mapToInt(ResultatJure::notesSaisies).sum(), membres.size() * criteres.size(),
                    finale, jury, s.getVersionNotes(), validation(active),
                    toutes.stream().filter(v -> !v.estActive()).map(v -> annulation(v, masque)).toList(),
                    masque && s.getPlanning().getAnnee().isActive() ? quiValide(s) : null);
        }

        private static ValidationVue validation(ValidationNotes v) {
            return v == null ? null : new ValidationVue(v.getId(), v.getValideeLe(), nom(v.getValideePar()),
                    v.getPublieeLe(), v.getPublieePar() == null ? null : nom(v.getPublieePar()));
        }

        /** Le motif peut citer les notes des autres jurés : celui qui siège ne le reçoit pas. */
        private static AnnulationVue annulation(ValidationNotes v, boolean masque) {
            return new AnnulationVue(v.getNoteFinale(), v.getValideeLe(), nom(v.getValideePar()), v.getAnnuleeLe(),
                    nom(v.getAnnuleePar()), masque ? null : v.getMotif());
        }

        /** Le lecteur siège : qui d'autre peut valider, d'après les comptes actifs du moment. */
        private String quiValide(Soutenance s) {
            Set<Long> jury = s.getMembres().stream().map(m -> m.getUtilisateur().getId()).collect(Collectors.toSet());
            Utilisateur responsable = s.getPlanning().getFiliere().getResponsable();
            boolean responsableLibre = responsable != null && responsable.isActif()
                    && !jury.contains(responsable.getId());
            boolean administrateurLibre = administrateurs.stream().anyMatch(id -> !jury.contains(id));
            if (responsableLibre) {
                return administrateurLibre ? "Le responsable de la filière ou un autre administrateur doit la valider."
                        : "Le responsable de la filière doit la valider.";
            }
            if (!administrateurLibre) {
                return "Un autre administrateur, qui ne siège pas dans ce jury, doit la valider : aucun compte actif "
                        + "ne le permet pour l'instant.";
            }
            return administrateurs.contains(lecteurId) ? "Un autre administrateur doit la valider."
                    : "Un administrateur doit la valider.";
        }

        private ResultatJure jure(MembreJury m, List<Integer> ponderations, List<BigDecimal> siennes,
                boolean visibles) {
            int saisies = (int) siennes.stream().filter(Objects::nonNull).count();
            return new ResultatJure(m.getRole(), nom(m.getUtilisateur()), estLecteur(m), saisies,
                    visibles ? siennes : null, visibles ? NoteFinale.moyenne(ponderations, siennes) : null);
        }

        /** Dans l'ordre des critères ; {@code null} là où rien n'est noté. */
        private List<BigDecimal> notesDe(MembreJury m, List<Critere> criteres) {
            Map<Long, BigDecimal> siennes = parMembre.getOrDefault(m.getId(), Map.of());
            return criteres.stream().map(c -> siennes.get(c.getId())).toList();
        }

        private boolean estLecteur(MembreJury m) {
            return m.getUtilisateur().getId().equals(lecteurId);
        }

        private static String nom(Utilisateur u) {
            return u.getPrenom() + " " + u.getNom();
        }
    }
}
