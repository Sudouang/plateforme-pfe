package td.insta.pfe.binome;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvitationRepository extends JpaRepository<Invitation, Long> {

    Optional<Invitation> findByGroupeIdAndStatut(Long groupeId, StatutInvitation statut);

    List<Invitation> findByGroupeId(Long groupeId);

    /** Dernière invitation du groupe à avoir reçu cette issue (la plus récente d'abord). */
    Optional<Invitation> findFirstByGroupeIdAndStatutOrderByDateReponseDescIdDesc(Long groupeId,
            StatutInvitation statut);

    /** Invitations qui attendent la réponse de cet étudiant, pour cette année, les plus anciennes d'abord. */
    @Query("""
            select i from Invitation i join fetch i.groupe g
            where i.invite.id = :etudiantId and i.statut = td.insta.pfe.binome.StatutInvitation.EN_ATTENTE
              and g.annee.id = :anneeId
            order by i.dateEnvoi, i.id""")
    List<Invitation> recues(@Param("etudiantId") Long etudiantId, @Param("anneeId") Long anneeId);

    /** Invitations en attente des groupes d'une filière pour cette année. */
    @Query("""
            select i from Invitation i join fetch i.groupe g
            where g.filiere.id = :filiereId and g.annee.id = :anneeId
              and i.statut = td.insta.pfe.binome.StatutInvitation.EN_ATTENTE""")
    List<Invitation> enAttenteDeLaFiliere(@Param("filiereId") Long filiereId, @Param("anneeId") Long anneeId);

    /** Nombre d'invitations en attente par filière pour cette année : [filiereId, nombre]. */
    @Query("""
            select i.groupe.filiere.id, count(i) from Invitation i
            where i.groupe.annee.id = :anneeId and i.statut = td.insta.pfe.binome.StatutInvitation.EN_ATTENTE
            group by i.groupe.filiere.id""")
    List<Object[]> enAttenteParFiliere(@Param("anneeId") Long anneeId);
}
