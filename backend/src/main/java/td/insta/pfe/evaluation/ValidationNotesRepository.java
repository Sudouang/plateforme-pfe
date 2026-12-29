package td.insta.pfe.evaluation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ValidationNotesRepository extends JpaRepository<ValidationNotes, Long> {

    /** La validation en cours de cette soutenance, si ses notes sont validées. */
    Optional<ValidationNotes> findBySoutenanceIdAndActiveTrue(Long soutenanceId);

    /** Toutes les validations de ces plannings, annulées comprises, les plus récentes d'abord. */
    @Query("select v from ValidationNotes v join fetch v.valideePar left join fetch v.annuleePar"
            + " left join fetch v.publieePar"
            + " where v.soutenance.planning.id in :planningIds order by v.valideeLe desc, v.id desc")
    List<ValidationNotes> desPlannings(@Param("planningIds") Collection<Long> planningIds);
}
