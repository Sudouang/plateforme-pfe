package td.insta.pfe.reunion;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReunionRepository extends JpaRepository<Reunion, Long> {

    boolean existsByProjetId(Long projetId);

    /** Réunions de ces projets, la plus récente d'abord, avec leurs tâches. */
    @EntityGraph(attributePaths = {"creePar", "taches"})
    List<Reunion> findByProjetIdInOrderByDateReunionDescIdDesc(List<Long> projetIds);
}
