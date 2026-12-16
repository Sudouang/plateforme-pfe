package td.insta.pfe.compte;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfilExterneRepository extends JpaRepository<ProfilExterne, Long> {

    List<ProfilExterne> findByIdIn(Collection<Long> ids);
}
