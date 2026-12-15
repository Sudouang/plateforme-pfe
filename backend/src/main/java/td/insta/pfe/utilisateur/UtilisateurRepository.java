package td.insta.pfe.utilisateur;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

    /** L'adresse doit déjà être normalisée (voir {@link Utilisateur#normaliserEmail}). */
    Optional<Utilisateur> findByEmail(String email);

    boolean existsByRole(Role role);

    List<Utilisateur> findByRoleInAndActifTrueOrderByNomAscPrenomAsc(Collection<Role> roles);

    boolean existsByEmail(String email);

    boolean existsByEmailEndingWith(String suffixe);

    /** Parmi ces adresses, celles déjà utilisées (import CSV, US-12). */
    @Query("select u.email from Utilisateur u where u.email in :emails")
    List<String> emailsExistants(@Param("emails") Collection<String> emails);

    boolean existsByEmailAndIdNot(String email, Long id);

    /**
     * Recherche paginée ; chaque critère null est ignoré. {@code motif} est déjà en
     * minuscules et entouré de %.
     */
    @Query("""
            select u from Utilisateur u
            where (:role is null or u.role = :role)
              and (:actif is null or u.actif = :actif)
              and (:motif is null or lower(u.nom) like :motif or lower(u.prenom) like :motif
                   or u.email like :motif)
            """)
    Page<Utilisateur> rechercher(Role role, Boolean actif, String motif, Pageable pagination);
}
