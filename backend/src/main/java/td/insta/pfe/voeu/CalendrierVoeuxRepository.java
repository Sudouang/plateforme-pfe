package td.insta.pfe.voeu;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CalendrierVoeuxRepository extends JpaRepository<CalendrierVoeux, Long> {

    Optional<CalendrierVoeux> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    @EntityGraph(attributePaths = "auteur")
    List<CalendrierVoeux> findByAnneeId(Long anneeId);
}
