package td.insta.pfe.evaluation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface GrilleEvaluationRepository extends JpaRepository<GrilleEvaluation, Long> {

    @EntityGraph(attributePaths = { "criteres", "auteur" })
    Optional<GrilleEvaluation> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    @EntityGraph(attributePaths = { "criteres", "auteur" })
    List<GrilleEvaluation> findByAnneeIdAndFiliereIdIn(Long anneeId, Collection<Long> filiereIds);

    /**
     * US-50 : la grille, dont la ligne reste verrouillée jusqu'à la fin de la transaction. Sans les
     * critères dans la requête : PostgreSQL refuse de verrouiller une jointure externe.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GrilleEvaluation g where g.filiere.id = :filiereId and g.annee.id = :anneeId")
    Optional<GrilleEvaluation> verrouiller(@Param("filiereId") Long filiereId, @Param("anneeId") Long anneeId);

    boolean existsByFiliereId(Long filiereId);
}
