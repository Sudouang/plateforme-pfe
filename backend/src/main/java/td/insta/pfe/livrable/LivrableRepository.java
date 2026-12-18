package td.insta.pfe.livrable;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LivrableRepository extends JpaRepository<Livrable, Long> {

    @Query("select coalesce(max(l.version), 0) from Livrable l"
            + " where l.projet.id = :projetId and l.jalon.id = :jalonId")
    int derniereVersion(@Param("projetId") Long projetId, @Param("jalonId") Long jalonId);

    /** Toutes les versions déposées pour ces projets, les plus récentes d'abord. */
    @EntityGraph(attributePaths = {"jalon", "deposePar", "reluPar"})
    List<Livrable> findByProjetIdInOrderByJalonDateLimiteAscVersionDesc(Collection<Long> projets);

    /** Parmi ces jalons, ceux qui ont reçu au moins un livrable. */
    @Query("select distinct l.jalon.id from Livrable l where l.jalon.id in :jalons")
    List<Long> jalonsAvecLivrables(@Param("jalons") Collection<Long> jalons);

    /** US-33 : vrai si ce projet a déposé au moins une version pour ce jalon. */
    boolean existsByProjetIdAndJalonId(Long projetId, Long jalonId);
}
