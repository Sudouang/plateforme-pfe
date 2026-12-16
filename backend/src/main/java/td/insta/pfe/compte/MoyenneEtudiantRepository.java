package td.insta.pfe.compte;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MoyenneEtudiantRepository extends JpaRepository<MoyenneEtudiant, MoyenneEtudiant.Cle> {

    /** Moyennes de l'année pour ces étudiants. */
    @EntityGraph(attributePaths = "saisiePar")
    @Query("select m from MoyenneEtudiant m where m.cle.anneeId = :anneeId and m.cle.etudiantId in :etudiants")
    List<MoyenneEtudiant> deLAnnee(@Param("anneeId") Long anneeId, @Param("etudiants") Collection<Long> etudiants);
}
