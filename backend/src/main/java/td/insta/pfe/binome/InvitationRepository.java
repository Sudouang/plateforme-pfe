package td.insta.pfe.binome;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvitationRepository extends JpaRepository<Invitation, Long> {

    Optional<Invitation> findByGroupeIdAndStatut(Long groupeId, StatutInvitation statut);

    /** Invitations qui attendent la réponse de cet étudiant, pour cette année, les plus anciennes d'abord. */
    @Query("""
            select i from Invitation i join fetch i.groupe g
            where i.invite.id = :etudiantId and i.statut = td.insta.pfe.binome.StatutInvitation.EN_ATTENTE
              and g.annee.id = :anneeId
            order by i.dateEnvoi, i.id""")
    List<Invitation> recues(@Param("etudiantId") Long etudiantId, @Param("anneeId") Long anneeId);
}
