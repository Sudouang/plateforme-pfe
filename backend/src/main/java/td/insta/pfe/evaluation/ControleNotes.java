package td.insta.pfe.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.ConstatAnnee;
import td.insta.pfe.annee.ConstatAnnee.Element;
import td.insta.pfe.annee.ControleAnnee;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.PlanningRepository;
import td.insta.pfe.soutenance.Soutenance;

/**
 * Avant d'archiver une année (US-54) : des notes validées mais non publiées bloquent, car l'étudiant ne
 * verrait jamais son résultat. Des notes manquantes ou non validées se signalent. Aucune note n'est citée.
 */
@Component
class ControleNotes implements ControleAnnee {

    private final PlanningRepository plannings;
    private final ResultatsService resultats;

    ControleNotes(PlanningRepository plannings, ResultatsService resultats) {
        this.plannings = plannings;
        this.resultats = resultats;
    }

    @Override
    public List<ConstatAnnee> constats(AnneeUniversitaire annee, Long administrateurId) {
        List<Element> nonPubliees = new ArrayList<>();
        List<Element> nonValidees = new ArrayList<>();
        List<Element> manquantes = new ArrayList<>();
        for (Planning p : plannings.findByAnneeIdAndPublieLeIsNotNull(annee.getId())) {
            // Vide si la filière n'a pas de grille d'évaluation : toutes ses notes manquent alors.
            Map<Long, ResultatSoutenance> lus = resultats.duPlanning(administrateurId, p).stream()
                    .collect(Collectors.toMap(ResultatSoutenance::id, Function.identity()));
            for (Soutenance s : p.getSoutenances()) {
                ResultatSoutenance r = lus.get(s.getId());
                String nom = "« " + s.getProjet().getSujet().getTitre() + " », " + p.getFiliere().getCode();
                if (r == null || r.validation() == null && r.noteFinale() == null) {
                    manquantes.add(new Element("m" + s.getId(), nom));
                } else if (r.validation() == null) {
                    nonValidees.add(new Element("n" + s.getId(), nom));
                } else if (r.validation().publieeLe() == null) {
                    nonPubliees.add(new Element("v" + r.validation().id(), nom));
                }
            }
        }
        String publier = annee.isActive() ? "Le responsable de la filière doit publier tant que l'année est active."
                : "Rendez " + annee.getLibelle() + " active, demandez au responsable de publier les résultats, puis "
                        + "rendez de nouveau active l'année en cours et archivez.";
        return Stream.of(
                ConstatAnnee.siPresent(true, "résultat validé n'est pas publié", "résultats validés ne sont pas publiés",
                        publier, nonPubliees),
                ConstatAnnee.siPresent(false, "soutenance a des notes non validées",
                        "soutenances ont des notes non validées", "Les étudiants concernés n'auront pas de résultat.",
                        nonValidees),
                ConstatAnnee.siPresent(false, "soutenance a des notes manquantes",
                        "soutenances ont des notes manquantes", "Les étudiants concernés n'auront pas de résultat.",
                        manquantes))
                .flatMap(Function.identity()).toList();
    }
}
