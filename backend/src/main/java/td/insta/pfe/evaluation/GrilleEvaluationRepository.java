package td.insta.pfe.evaluation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GrilleEvaluationRepository extends JpaRepository<GrilleEvaluation, Long> {

    @EntityGraph(attributePaths = { "criteres", "auteur" })
    Optional<GrilleEvaluation> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    @EntityGraph(attributePaths = { "criteres", "auteur" })
    List<GrilleEvaluation> findByAnneeIdAndFiliereIdIn(Long anneeId, Collection<Long> filiereIds);

    boolean existsByFiliereId(Long filiereId);
}
