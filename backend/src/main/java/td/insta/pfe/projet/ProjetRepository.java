package td.insta.pfe.projet;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjetRepository extends JpaRepository<Projet, Long> {

    @EntityGraph(attributePaths = {"sujet", "encadrant"})
    Optional<Projet> findByGroupeId(Long groupeId);
}
