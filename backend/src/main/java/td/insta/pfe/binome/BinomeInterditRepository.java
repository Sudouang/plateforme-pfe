package td.insta.pfe.binome;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BinomeInterditRepository extends JpaRepository<BinomeInterdit, Long> {

    boolean existsByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    Optional<BinomeInterdit> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    @EntityGraph(attributePaths = "auteur")
    List<BinomeInterdit> findByAnneeId(Long anneeId);
}
