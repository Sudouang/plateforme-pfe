package td.insta.pfe.utilisateur;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

    /** L'adresse doit déjà être normalisée (voir {@link Utilisateur#normaliserEmail}). */
    Optional<Utilisateur> findByEmail(String email);

    boolean existsByRole(Role role);

    List<Utilisateur> findByRoleInAndActifTrueOrderByNomAscPrenomAsc(Collection<Role> roles);
}
