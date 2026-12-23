package td.insta.pfe.soutenance;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.soutenance.SalleDtos.DemandeSalle;
import td.insta.pfe.soutenance.SalleDtos.SalleVue;

/**
 * Gestion des salles de soutenance (US-38, BF-16). Hypothèses provisoires, à confirmer par
 * l'INSTA (backlog, H-01 à H-04) :
 * <ul>
 * <li>les salles sont communes à tout l'établissement ;</li>
 * <li>le nom est unique, sans tenir compte des majuscules ;</li>
 * <li>l'équipement est un texte libre facultatif ;</li>
 * <li>une salle n'est jamais supprimée, seulement désactivée.</li>
 * </ul>
 */
@Service
@Transactional
public class SalleService {

    private final SalleRepository salles;

    public SalleService(SalleRepository salles) {
        this.salles = salles;
    }

    @Transactional(readOnly = true)
    public List<SalleVue> lister() {
        return salles.findAllByOrderByNomAsc().stream().map(SalleVue::de).toList();
    }

    public SalleVue creer(DemandeSalle demande) {
        String nom = demande.nom().trim();
        if (salles.existsByNomIgnoreCase(nom)) {
            throw nomPris(nom);
        }
        return SalleVue.de(salles.save(new Salle(nom, demande.capacite(), demande.equipement())));
    }

    public SalleVue modifier(Long id, DemandeSalle demande) {
        Salle s = salle(id);
        String nom = demande.nom().trim();
        if (salles.existsByNomIgnoreCaseAndIdNot(nom, id)) {
            throw nomPris(nom);
        }
        s.modifier(nom, demande.capacite(), demande.equipement());
        return SalleVue.de(s);
    }

    public SalleVue changerActivation(Long id, boolean actif) {
        Salle s = salle(id);
        s.changerActivation(actif);
        return SalleVue.de(s);
    }

    private Salle salle(Long id) {
        return salles.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Salle introuvable."));
    }

    private static ResponseStatusException nomPris(String nom) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Une salle porte déjà le nom « " + nom + " ».");
    }
}
