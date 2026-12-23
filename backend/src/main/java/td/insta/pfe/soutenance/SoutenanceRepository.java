package td.insta.pfe.soutenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SoutenanceRepository extends JpaRepository<Soutenance, Long> {

    /** Soutenances des autres filières de l'année : leurs salles et leurs jurés sont pris (C-03, C-04). */
    @Query("select s from Soutenance s join fetch s.creneau join fetch s.salle"
            + " where s.planning.annee.id = :anneeId and s.planning.filiere.id <> :filiereId")
    List<Soutenance> desAutresFilieres(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);
}
