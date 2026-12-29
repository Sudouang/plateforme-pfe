package td.insta.pfe.sujet;

import java.util.List;

import org.springframework.stereotype.Component;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.ConstatAnnee;
import td.insta.pfe.annee.ConstatAnnee.Element;
import td.insta.pfe.annee.ControleAnnee;

/** Avant d'archiver une année (US-54) : les sujets soumis qui attendent encore une décision. */
@Component
class ControleSujets implements ControleAnnee {

    private final SujetRepository sujets;

    ControleSujets(SujetRepository sujets) {
        this.sujets = sujets;
    }

    @Override
    public List<ConstatAnnee> constats(AnneeUniversitaire annee, Long administrateurId) {
        List<Element> soumis = sujets.findByAnneeIdAndStatutOrderByTitreAscIdAsc(annee.getId(), StatutSujet.SOUMIS)
                .stream().map(s -> new Element("s" + s.getId(), "« " + s.getTitre() + " »")).toList();
        return ConstatAnnee.siPresent(false, "sujet attend une décision", "sujets attendent une décision",
                "Après l'archivage, plus aucune décision ne sera possible.", soumis).toList();
    }
}
