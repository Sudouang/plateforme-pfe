package td.insta.pfe.reprise;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.soutenance.VerrouPublication;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;

/** Ce que partagent les écritures de la page « Projets repris » (US-80) : année active, verrous et périmètre. */
@Component
class AnneeReprise {

    private final AnneeUniversitaireRepository annees;
    private final GardeAnnee garde;
    private final VerrouPublication verrouPublication;
    private final PerimetreFilieres perimetre;

    AnneeReprise(AnneeUniversitaireRepository annees, GardeAnnee garde, VerrouPublication verrouPublication,
            PerimetreFilieres perimetre) {
        this.annees = annees;
        this.garde = garde;
        this.verrouPublication = verrouPublication;
        this.perimetre = perimetre;
    }

    AnneeUniversitaire active() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit(
                "Aucune année universitaire n'est active : un projet se reprend dans l'année active."));
    }

    /** L'année active, verrouillée jusqu'à la fin de la transaction, toujours dans le même ordre (US-54). */
    AnneeUniversitaire verrouiller() {
        verrouPublication.garderPendantLaTransaction();
        AnneeUniversitaire active = annees.verrouiller(active().getId()).orElseThrow();
        garde.exigerActive(active.getId());
        return active;
    }

    Set<Long> filieres(Long utilisateurId) {
        return perimetre.de(utilisateurId).stream().map(Filiere::getId).collect(Collectors.toSet());
    }

    static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    static ResponseStatusException introuvable(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
