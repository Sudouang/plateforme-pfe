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

    /** US-80 : le résultat de cette soutenance est-il publié ? */
    boolean existsBySoutenanceIdAndActiveTrueAndPublieeLeIsNotNull(Long soutenanceId);

    /** Toutes les validations de ces plannings, annulées comprises, les plus récentes d'abord. */
    @Query("select v from ValidationNotes v join fetch v.valideePar left join fetch v.annuleePar"
            + " left join fetch v.publieePar"
            + " where v.soutenance.planning.id in :planningIds order by v.valideeLe desc, v.id desc")
    List<ValidationNotes> desPlannings(@Param("planningIds") Collection<Long> planningIds);

    /** US-53, US-54 : les résultats publiés de cet étudiant, dans les plannings publiés de toutes les années. */
    @Query("select v from ValidationNotes v join v.soutenance s join s.projet.groupe.membres m"
            + " where m.etudiant.id = :etudiantId and v.active = true and v.publieeLe is not null"
            + " and s.planning.publieLe is not null order by v.id")
    List<ValidationNotes> publieesPour(@Param("etudiantId") Long etudiantId);

    /** US-53 : cet étudiant a-t-il un résultat publié pour l'année active ? */
    @Query("select count(v) > 0 from ValidationNotes v join v.soutenance s join s.projet.groupe.membres m"
            + " where m.etudiant.id = :etudiantId and v.active = true and v.publieeLe is not null"
            + " and s.planning.publieLe is not null and s.planning.annee.active = true")
    boolean publieeCetteAnnee(@Param("etudiantId") Long etudiantId);
}
