package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Envois de convocations (US-78). */
public interface EnvoiConvocationsRepository extends JpaRepository<EnvoiConvocations, Long> {

    Optional<EnvoiConvocations> findByPlanningIdAndPublicationDu(Long planningId, Instant publicationDu);
}
