package td.insta.pfe.sujet;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SujetRepository extends JpaRepository<Sujet, Long> {

    /** Les sujets d'un enseignant, les plus récemment modifiés d'abord. */
    @EntityGraph(attributePaths = {"annee", "filieres"})
    List<Sujet> findByAuteurIdOrderByDateModificationDesc(Long auteurId);

    @EntityGraph(attributePaths = {"auteur", "annee", "filieres", "filieres.departement"})
    Optional<Sujet> findWithDetailsById(Long id);

    /** Domaines déjà employés, pour l'aide à la saisie. */
    @Query("select distinct s.domaine from Sujet s order by s.domaine")
    List<String> domaines();
}
