package td.insta.pfe.structure;

import java.util.List;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Filières actives, lisibles par tout utilisateur connecté : formulaire de sujet (US-14),
 * filtres du catalogue (US-17).
 */
@RestController
public class FiliereController {

    private final FiliereRepository filieres;

    public FiliereController(FiliereRepository filieres) {
        this.filieres = filieres;
    }

    public record FiliereOption(Long id, String code, String nom, Niveau niveau, String departementNom) {
    }

    @GetMapping("/api/filieres")
    @Transactional(readOnly = true)
    public List<FiliereOption> actives() {
        return filieres.findByActifTrueOrderByDepartementNomAscNomAsc().stream()
                .map(f -> new FiliereOption(f.getId(), f.getCode(), f.getNom(), f.getNiveau(),
                        f.getDepartement().getNom()))
                .toList();
    }
}
