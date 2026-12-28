package td.insta.pfe.soutenance;

import java.util.Optional;

import org.springframework.stereotype.Component;

/**
 * Les envois en cours d'une filière pour une année (US-79), quelle que soit leur nature : pendant
 * l'envoi de l'avis de retrait, ni une nouvelle génération ni une nouvelle publication ne passent,
 * et pendant l'envoi des convocations, la publication ne se retire pas.
 */
@Component
class EnvoisFiliere {

    private final EnvoiConvocationsRepository envois;
    private final EnvoisEnCours enCours;

    EnvoisFiliere(EnvoiConvocationsRepository envois, EnvoisEnCours enCours) {
        this.envois = envois;
        this.enCours = enCours;
    }

    Optional<EnvoiConvocations> enCours(Long filiereId, Long anneeId) {
        return envois.findByFiliereIdAndAnneeId(filiereId, anneeId).stream()
                .filter(e -> enCours.contient(e.getId())).findFirst();
    }

    /** Refuse pendant l'envoi d'un avis de retrait ; {@code pour} finit la phrase, « pour générer à nouveau ». */
    void refuserPendantAvisDeRetrait(Long filiereId, Long anneeId, String code, String pour) {
        if (enCours(filiereId, anneeId).filter(e -> e.getNature() == NatureEnvoi.RETRAIT).isPresent()) {
            throw AjustementsPlanning.conflit("L'avis de retrait de la publication de " + code
                    + " est en cours d'envoi : attendez qu'il se termine " + pour + ".");
        }
    }
}
