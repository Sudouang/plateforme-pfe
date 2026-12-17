package td.insta.pfe.notification;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** Les plus récentes d'abord. */
    Page<Notification> findByDestinataireIdOrderByCreeLeDescIdDesc(Long destinataireId, Pageable page);

    long countByDestinataireIdAndLueLeIsNull(Long destinataireId);

    Optional<Notification> findByIdAndDestinataireId(Long id, Long destinataireId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Notification n set n.lueLe = :maintenant where n.destinataire.id = :destinataireId"
            + " and n.lueLe is null")
    int toutMarquerLu(@Param("destinataireId") Long destinataireId, @Param("maintenant") Instant maintenant);

    /** Supprime les notifications lues avant cette date ; les non lues restent. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Notification n where n.lueLe < :limite")
    int purgerLuesAvant(@Param("limite") Instant limite);
}
