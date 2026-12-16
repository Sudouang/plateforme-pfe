package td.insta.pfe.binome;

import java.util.Optional;

/**
 * Ce qui peut empêcher la formation des binômes d'une filière une année donnée, au-delà de la
 * règle du responsable : la date limite des vœux passée, les groupes sont figés (US-22).
 */
public interface VerrouFormation {

    /** Explication à montrer à l'étudiant si les binômes ne peuvent plus se former, vide sinon. */
    Optional<String> raison(Long filiereId, Long anneeId);
}
