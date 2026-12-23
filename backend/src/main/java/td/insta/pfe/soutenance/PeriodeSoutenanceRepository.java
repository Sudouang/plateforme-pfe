package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PeriodeSoutenanceRepository extends JpaRepository<PeriodeSoutenance, Long> {

    Optional<PeriodeSoutenance> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    List<PeriodeSoutenance> findByAnneeId(Long anneeId);
}
