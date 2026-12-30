package td.insta.pfe.soutenance;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SoutenanceRepository extends JpaRepository<Soutenance, Long> {

    /** Soutenances des autres filières de l'année : leurs salles et leurs jurés sont pris (C-03, C-04). */
    @Query("select s from Soutenance s join fetch s.creneau join fetch s.salle"
            + " where s.planning.annee.id = :anneeId and s.planning.filiere.id <> :filiereId")
    List<Soutenance> desAutresFilieres(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);

    /** US-45 : les soutenances publiées de l'année où cette personne siège. */
    @Query("select distinct s from Soutenance s join s.membres m join fetch s.creneau join fetch s.salle"
            + " where m.utilisateur.id = :utilisateurId and s.planning.annee.id = :anneeId"
            + " and s.statut = td.insta.pfe.soutenance.StatutSoutenance.PLANIFIEE")
    List<Soutenance> publieesOuSiege(@Param("utilisateurId") Long utilisateurId, @Param("anneeId") Long anneeId);

    /** US-45 : les soutenances publiées de l'année active dans cette salle. */
    @Query("select s from Soutenance s where s.salle.id = :salleId and s.planning.annee.active = true"
            + " and s.statut = td.insta.pfe.soutenance.StatutSoutenance.PLANIFIEE")
    List<Soutenance> publieesDansLaSalle(@Param("salleId") Long salleId);

    /** US-80 : la soutenance de ce projet, dans un brouillon ou un planning publié. */
    @EntityGraph(attributePaths = "creneau")
    Optional<Soutenance> findByProjetId(Long projetId);

    /** US-80 : ce projet a-t-il été laissé sans place par une génération ? */
    @Query("select count(n) > 0 from SoutenanceNonPlacee n where n.projet.id = :projetId")
    boolean nonPlacee(@Param("projetId") Long projetId);

    /** US-45 : la soutenance de ce projet est-elle publiée ? */
    boolean existsByProjetIdAndStatut(Long projetId, StatutSoutenance statut);
}
