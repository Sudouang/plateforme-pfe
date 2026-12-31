package td.insta.pfe.parametre;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ParametreRepository extends JpaRepository<Parametre, String> {

    /** Pour modifier un réglage : deux changements simultanés passent l'un après l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Parametre p where p.cle = :cle")
    Optional<Parametre> aModifier(@Param("cle") String cle);
}
