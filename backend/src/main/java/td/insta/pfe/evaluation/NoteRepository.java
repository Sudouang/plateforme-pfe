package td.insta.pfe.evaluation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import td.insta.pfe.soutenance.MembreJury;

public interface NoteRepository extends JpaRepository<Note, Long> {

    List<Note> findByMembreId(Long membreId);

    /** US-80 : au moins une note a-t-elle été donnée à cette soutenance ? */
    boolean existsByMembreSoutenanceId(Long soutenanceId);

    /** US-51 : toutes les notes données dans ces plannings, en une requête. */
    @Query("select n from Note n where n.membre.soutenance.planning.id in :planningIds")
    List<Note> desPlannings(@Param("planningIds") Collection<Long> planningIds);

    /** US-53 : les notes données à ces soutenances, avec leur critère et leur juré, en une requête. */
    @Query("select n from Note n join fetch n.critere join fetch n.membre m where m.soutenance.id in :soutenanceIds")
    List<Note> desSoutenances(@Param("soutenanceIds") Collection<Long> soutenanceIds);

    /** Parmi ces grilles, celles dont au moins un critère est déjà noté : elles ne se modifient plus. */
    @Query("select distinct n.critere.grille.id from Note n where n.critere.grille.id in :grilleIds")
    Set<Long> grillesNotees(@Param("grilleIds") Collection<Long> grilleIds);

    /** La place de cette personne dans le jury d'une soutenance publiée de l'année active, si elle y siège. */
    @Query("select m from MembreJury m join fetch m.soutenance s join fetch s.planning p join fetch p.annee"
            + " join fetch p.filiere join fetch s.creneau join fetch s.salle"
            + " where s.id = :soutenanceId and m.utilisateur.id = :utilisateurId"
            + " and p.publieLe is not null and p.annee.active = true")
    Optional<MembreJury> placeDansLeJury(@Param("soutenanceId") Long soutenanceId,
            @Param("utilisateurId") Long utilisateurId);
}
