package td.insta.pfe.structure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartementRepository extends JpaRepository<Departement, Long> {

    boolean existsByCode(String code);

    Optional<Departement> findByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    List<Departement> findAllByOrderByNomAsc();
}
