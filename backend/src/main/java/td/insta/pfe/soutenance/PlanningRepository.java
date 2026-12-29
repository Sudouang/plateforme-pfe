package td.insta.pfe.soutenance;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanningRepository extends JpaRepository<Planning, Long> {

    Optional<Planning> findByFiliereIdAndAnneeId(Long filiereId, Long anneeId);

    List<Planning> findByAnneeId(Long anneeId);

    /** US-48 : les plannings publiés d'une année, toutes filières confondues. */
    List<Planning> findByAnneeIdAndPublieLeIsNotNull(Long anneeId);

    /** US-51 : les plannings publiés de ces filières. */
    List<Planning> findByAnneeIdAndFiliereIdInAndPublieLeIsNotNull(Long anneeId, Collection<Long> filiereIds);

    /** US-54 : hors de l'année active, les plannings publiés des filières où cet étudiant avait un groupe. */
    @Query("select p from Planning p join fetch p.filiere join fetch p.annee a"
            + " where a.active is null and p.publieLe is not null and exists (select m.id from MembreGroupe m"
            + " where m.etudiant.id = :etudiantId and m.groupe.annee = a and m.groupe.filiere = p.filiere)"
            + " order by a.dateDebut desc, p.id")
    List<Planning> publiesAvant(@Param("etudiantId") Long etudiantId);
}
