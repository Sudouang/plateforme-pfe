package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Envois de convocations (US-78) et d'avis de retrait (US-79). */
public interface EnvoiConvocationsRepository extends JpaRepository<EnvoiConvocations, Long> {

    Optional<EnvoiConvocations> findByPlanningIdAndPublicationDuAndNature(Long planningId, Instant publicationDu,
            NatureEnvoi nature);

    /** Retrouve un envoi par sa publication, même si le planning a été supprimé depuis (US-79). */
    Optional<EnvoiConvocations> findByFiliereIdAndAnneeIdAndPublicationDuAndNature(Long filiereId, Long anneeId,
            Instant publicationDu, NatureEnvoi nature);

    List<EnvoiConvocations> findByFiliereIdAndAnneeIdAndNatureOrderByPublicationDuDesc(Long filiereId, Long anneeId,
            NatureEnvoi nature);

    List<EnvoiConvocations> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    List<EnvoiConvocations> findByAnneeId(Long anneeId);
}
