package td.insta.pfe.evaluation;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.evaluation.MesResultatsDtos.MonResultat;
import td.insta.pfe.evaluation.MesResultatsDtos.MoyenneCritere;

/**
 * Les résultats publiés d'un étudiant (US-53, BF-24), années passées comprises (US-54). Avant la publication, la réponse
 * est la même que les notes soient absentes, saisies, validées ou annulées : elle ne donne aucun indice.
 *
 * <p>La note finale est celle figée à la validation. Les moyennes par critère viennent des notes, qui ne
 * changent plus depuis la validation ; arrondies une à une, elles peuvent redonner la note finale à 0,01
 * près, ce que la page explique.
 */
@Service
@Transactional(readOnly = true)
public class MesResultatsService {

    private final ValidationNotesRepository validations;
    private final NoteRepository notes;

    public MesResultatsService(ValidationNotesRepository validations, NoteRepository notes) {
        this.validations = validations;
        this.notes = notes;
    }

    /** @param etudiantId l'identité lue dans le jeton, jamais dans un paramètre de la requête */
    public List<MonResultat> mes(Long etudiantId) {
        List<ValidationNotes> publiees = validations.publieesPour(etudiantId);
        Map<Long, List<Note>> parSoutenance = notes
                .desSoutenances(publiees.stream().map(v -> v.getSoutenance().getId()).toList()).stream()
                .collect(Collectors.groupingBy(n -> n.getMembre().getSoutenance().getId()));
        return publiees.stream()
                .map(v -> resultat(v, parSoutenance.getOrDefault(v.getSoutenance().getId(), List.of()))).toList();
    }

    /** Pour le tableau de bord, qui signale le résultat de l'année active sans donner la note. */
    public boolean publie(Long etudiantId) {
        return validations.publieeCetteAnnee(etudiantId);
    }

    private static MonResultat resultat(ValidationNotes v, List<Note> donnees) {
        // La grille est bloquée dès la première note : les critères notés sont toute la grille.
        List<MoyenneCritere> criteres = donnees.stream()
                .collect(Collectors.groupingBy(Note::getCritere)).entrySet().stream()
                .sorted(Comparator.comparingInt(e -> e.getKey().getOrdre()))
                .map(e -> new MoyenneCritere(e.getKey().getLibelle(), e.getKey().getPonderation(),
                        NoteFinale.moyenneCritere(e.getValue().stream().map(Note::getValeur).toList())))
                .toList();
        return new MonResultat(v.getSoutenance().getId(), v.getNoteFinale(), v.getPublieeLe(), criteres);
    }
}
