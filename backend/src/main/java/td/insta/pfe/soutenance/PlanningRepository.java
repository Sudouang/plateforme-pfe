package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanningRepository extends JpaRepository<Planning, Long> {

    Optional<Planning> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    List<Planning> findByAnneeId(Long anneeId);
}
