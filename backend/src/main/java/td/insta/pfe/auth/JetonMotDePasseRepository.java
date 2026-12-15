package td.insta.pfe.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface JetonMotDePasseRepository extends JpaRepository<JetonMotDePasse, Long> {

    @EntityGraph(attributePaths = "utilisateur")
    Optional<JetonMotDePasse> findByEmpreinte(String empreinte);

    /** Rend inutilisables les jetons encore valides d'un compte (un seul lien actif à la fois). */
    @Modifying
    @Query("""
            update JetonMotDePasse j set j.utiliseLe = :maintenant
            where j.utilisateur.id = :utilisateurId and j.utiliseLe is null
            """)
    int invaliderPour(Long utilisateurId, Instant maintenant);
}
