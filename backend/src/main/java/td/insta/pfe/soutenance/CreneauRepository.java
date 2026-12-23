package td.insta.pfe.soutenance;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CreneauRepository extends JpaRepository<Creneau, Long> {

    List<Creneau> findByPeriodeIdInOrderByDateAscHeureDebutAsc(Collection<Long> periodeIds);

    long countByPeriodeId(Long periodeId);

    /** Exécutée tout de suite : les nouveaux créneaux peuvent reprendre les mêmes heures. */
    @Modifying(flushAutomatically = true)
    @Query("delete from Creneau c where c.periode.id = :periodeId")
    void supprimerDeLaPeriode(Long periodeId);
}
