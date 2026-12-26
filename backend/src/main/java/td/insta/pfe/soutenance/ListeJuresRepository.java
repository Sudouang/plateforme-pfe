package td.insta.pfe.soutenance;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListeJuresRepository extends JpaRepository<ListeJures, Long> {

    @EntityGraph(attributePaths = { "jures", "auteur" })
    Optional<ListeJures> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);
}
