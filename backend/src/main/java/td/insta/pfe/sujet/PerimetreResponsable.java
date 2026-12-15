package td.insta.pfe.sujet;

import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;

/** L'année active et les filières actives dont l'utilisateur est le responsable (US-18). */
@Component
class PerimetreResponsable {

    private final AnneeUniversitaireRepository annees;
    private final FiliereRepository filieres;

    PerimetreResponsable(AnneeUniversitaireRepository annees, FiliereRepository filieres) {
        this.annees = annees;
        this.filieres = filieres;
    }

    record Perimetre(AnneeUniversitaire annee, List<Filiere> filieres) {
        List<Long> filiereIds() {
            return filieres.stream().map(Filiere::getId).toList();
        }
    }

    Perimetre de(Long responsableId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "Aucune année universitaire n'est active."));
        List<Filiere> siennes = filieres.findByResponsableIdAndActifTrue(responsableId).stream()
                .sorted(Comparator.comparing(Filiere::getCode)).toList();
        if (siennes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Vous n'êtes responsable d'aucune filière active : l'administrateur doit vous en confier une.");
        }
        return new Perimetre(annee, siennes);
    }
}
