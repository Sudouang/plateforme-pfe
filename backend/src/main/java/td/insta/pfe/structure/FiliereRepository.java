package td.insta.pfe.structure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FiliereRepository extends JpaRepository<Filiere, Long> {

    boolean existsByCode(String code);

    Optional<Filiere> findByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    @EntityGraph(attributePaths = {"departement", "responsable"})
    List<Filiere> findAllByOrderByNomAsc();

    @EntityGraph(attributePaths = {"departement", "responsable"})
    List<Filiere> findByDepartementIdOrderByNomAsc(Long departementId);

    @EntityGraph(attributePaths = "departement")
    List<Filiere> findByActifTrueOrderByDepartementNomAscNomAsc();

    List<Filiere> findByDepartementIdAndActifTrue(Long departementId);

    List<Filiere> findByResponsableIdAndActifTrue(Long responsableId);

    @Query("select f.departement.id, count(f) from Filiere f group by f.departement.id")
    List<Object[]> compterParDepartement();
}
