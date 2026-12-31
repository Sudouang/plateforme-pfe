package td.insta.pfe.compte;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProfilEtudiantRepository extends JpaRepository<ProfilEtudiant, Long> {

    boolean existsByMatricule(String matricule);

    boolean existsByMatriculeAndIdNot(String matricule, Long id);

    /** Parmi ces matricules, ceux déjà attribués (import CSV, US-12). */
    Optional<ProfilEtudiant> findByMatricule(String matricule);

    @Query("select p.matricule from ProfilEtudiant p where p.matricule in :matricules")
    List<String> matriculesExistants(@Param("matricules") Collection<String> matricules);

    @EntityGraph(attributePaths = "filiere")
    List<ProfilEtudiant> findByIdIn(Collection<Long> ids);

    /** Étudiants inscrits dans une filière (choix d'un binôme, US-20). */
    @EntityGraph(attributePaths = "utilisateur")
    List<ProfilEtudiant> findByFiliereId(Long filiereId);

    /** Effectif de chaque filière : [filiereId, étudiants]. */
    @Query("select p.filiere.id, count(p) from ProfilEtudiant p group by p.filiere.id")
    List<Object[]> effectifs();
}
