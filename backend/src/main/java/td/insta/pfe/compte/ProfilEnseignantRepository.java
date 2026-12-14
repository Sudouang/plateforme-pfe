package td.insta.pfe.compte;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfilEnseignantRepository extends JpaRepository<ProfilEnseignant, Long> {

    @EntityGraph(attributePaths = "departement")
    List<ProfilEnseignant> findByIdIn(Collection<Long> ids);
}
