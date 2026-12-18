package td.insta.pfe.jalon;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JalonRepository extends JpaRepository<Jalon, Long> {

    List<Jalon> findByFiliereIdAndAnneeIdOrderByDateLimiteAscIdAsc(Long filiereId, Long anneeId);

    @EntityGraph(attributePaths = {"filiere", "modifiePar"})
    List<Jalon> findByAnneeIdAndFiliereIdInOrderByDateLimiteAscIdAsc(Long anneeId, Collection<Long> filieres);

    /** US-33 : jalons d'une année dont la date limite tombe dans cet intervalle (bornes comprises). */
    @EntityGraph(attributePaths = {"filiere"})
    List<Jalon> findByAnneeIdAndDateLimiteBetweenOrderByDateLimiteAscIdAsc(Long anneeId, LocalDate du, LocalDate au);
}
