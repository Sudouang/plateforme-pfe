package td.insta.pfe.affectation;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampagneAffectationRepository extends JpaRepository<CampagneAffectation, Long> {

    @EntityGraph(attributePaths = "lanceePar")
    Optional<CampagneAffectation> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    @EntityGraph(attributePaths = "lanceePar")
    List<CampagneAffectation> findByAnneeId(Long anneeId);
}
