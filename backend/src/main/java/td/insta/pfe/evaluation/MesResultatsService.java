package td.insta.pfe.evaluation;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.evaluation.MesResultatsDtos.MonResultat;
import td.insta.pfe.evaluation.MesResultatsDtos.MoyenneCritere;

/**
 * Les résultats publiés d'un étudiant pour l'année active (US-53, BF-24). Avant la publication, la réponse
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
        return validations.publieesPour(etudiantId).stream().map(this::resultat).toList();
    }

    /** Pour le tableau de bord, qui signale le résultat sans donner la note. */
    public boolean publie(Long etudiantId) {
        return !validations.publieesPour(etudiantId).isEmpty();
    }

    private MonResultat resultat(ValidationNotes v) {
        Long soutenanceId = v.getSoutenance().getId();
        // La grille est bloquée dès la première note : les critères notés sont toute la grille.
        List<MoyenneCritere> criteres = notes.deLaSoutenance(soutenanceId).stream()
                .collect(Collectors.groupingBy(Note::getCritere)).entrySet().stream()
                .sorted(Comparator.comparingInt(e -> e.getKey().getOrdre()))
                .map(e -> new MoyenneCritere(e.getKey().getLibelle(), e.getKey().getPonderation(),
                        NoteFinale.moyenneCritere(e.getValue().stream().map(Note::getValeur).toList())))
                .toList();
        return new MonResultat(soutenanceId, v.getNoteFinale(), v.getPublieeLe(), criteres);
    }
}
