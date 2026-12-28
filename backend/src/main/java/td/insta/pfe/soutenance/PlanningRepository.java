package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanningRepository extends JpaRepository<Planning, Long> {

    Optional<Planning> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    List<Planning> findByAnneeId(Long anneeId);

    /** US-48 : les plannings publiés d'une année, toutes filières confondues. */
    List<Planning> findByAnneeIdAndPublieLeIsNotNull(Long anneeId);
}
