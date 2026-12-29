package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.CritereVue;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatJure;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;
import td.insta.pfe.evaluation.ResultatsDtos.Resultats;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatsFiliere;
import td.insta.pfe.soutenance.MembreJury;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.PlanningRepository;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Avancement de la notation et note finale de chaque soutenance publiée de l'année active (US-51). Rien
 * n'est enregistré : la note est recalculée à chaque lecture, tant que les notes restent modifiables ;
 * la validation (US-52) la figera. Un juré absent laisse la soutenance sans note finale (H-37).
 *
 * <p>Le responsable de la filière et l'administrateur voient le détail par juré une fois tout noté (H-38).
 * S'ils siègent eux-mêmes, les notes des autres ne leur sont jamais envoyées : ils pourraient sinon
 * changer les leurs après les avoir lues.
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
    private final Clock horloge;

    public ResultatsService(PerimetreFilieres perimetre, AnneeUniversitaireRepository annees,
            PlanningRepository plannings, GrilleEvaluationRepository grilles, NoteRepository notes, Clock horloge) {
        this.perimetre = perimetre;
        this.annees = annees;
        this.plannings = plannings;
        this.grilles = grilles;
        this.notes = notes;
        this.horloge = horloge;
    }

    /** Une seule requête par sorte de données, pour toutes les filières de l'utilisateur. */
    public Resultats resultats(Long utilisateurId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "Aucune année universitaire n'est active."));
        List<Filiere> filieres = perimetre.de(utilisateurId);
        List<Long> filiereIds = filieres.stream().map(Filiere::getId).toList();
        Map<Long, Planning> publies = plannings
                .findByAnneeIdAndFiliereIdInAndPublieLeIsNotNull(annee.getId(), filiereIds).stream()
                .collect(Collectors.toMap(p -> p.getFiliere().getId(), Function.identity()));
        Map<Long, GrilleEvaluation> parFiliere = grilles.findByAnneeIdAndFiliereIdIn(annee.getId(), filiereIds)
                .stream().collect(Collectors.toMap(g -> g.getFiliere().getId(), Function.identity()));
        Lecture lecture = lecture(utilisateurId, publies.values());
        return new Resultats(annee.getLibelle(), filieres.stream()
                .map(f -> lecture.filiere(f, publies.get(f.getId()), parFiliere.get(f.getId()))).toList());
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
        return new Lecture(utilisateurId, horloge.instant(), notes
                .desPlannings(publies.stream().map(Planning::getId).toList()).stream()
                .collect(Collectors.groupingBy(n -> n.getMembre().getId(),
                        Collectors.toMap(n -> n.getCritere().getId(), Note::getValeur))));
    }

    /** Qui lit, quand, et les notes déjà chargées : par membre du jury, puis par critère. */
    private record Lecture(Long lecteurId, Instant maintenant, Map<Long, Map<Long, BigDecimal>> parMembre) {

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
            BigDecimal finale = NoteFinale.calculer(ponderations, parJure);
            boolean siege = membres.stream().anyMatch(this::estLecteur);

            List<ResultatJure> jury = new ArrayList<>();
            for (int i = 0; i < membres.size(); i++) {
                MembreJury m = membres.get(i);
                // Celui qui siège ne reçoit que les siennes ; les autres lecteurs, tout ou rien.
                boolean visibles = siege ? estLecteur(m) : finale != null;
                jury.add(jure(m, ponderations, parJure.get(i), visibles));
            }
            return new ResultatSoutenance(s.getId(), s.getProjet().getSujet().getTitre(),
                    s.getProjet().getGroupe().getMembres().stream().map(m -> nom(m.getEtudiant())).toList(),
                    s.getCreneau().getDate(), s.getCreneau().getHeureDebut(), s.getCreneau().getHeureFin(),
                    s.getSalle().getNom(), s.estCommencee(maintenant), siege,
                    jury.stream().mapToInt(ResultatJure::notesSaisies).sum(), membres.size() * criteres.size(),
                    finale, jury);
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
