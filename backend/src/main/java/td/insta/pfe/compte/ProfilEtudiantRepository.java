package td.insta.pfe.compte;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfilEtudiantRepository extends JpaRepository<ProfilEtudiant, Long> {

    boolean existsByMatricule(String matricule);

    boolean existsByMatriculeAndIdNot(String matricule, Long id);

    @EntityGraph(attributePaths = "filiere")
    List<ProfilEtudiant> findByIdIn(Collection<Long> ids);
}
