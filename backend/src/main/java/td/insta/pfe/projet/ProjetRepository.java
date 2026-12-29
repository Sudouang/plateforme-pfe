package td.insta.pfe.projet;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import td.insta.pfe.structure.Filiere;

public interface ProjetRepository extends JpaRepository<Projet, Long> {

    @EntityGraph(attributePaths = {"sujet", "encadrant"})
    Optional<Projet> findByGroupeId(Long groupeId);

    /** Projets d'une filière pour une année, avec sujet et encadrant (jalons, US-26). */
    @Query("select p from Projet p join fetch p.sujet join fetch p.encadrant join fetch p.groupe g"
            + " where g.filiere.id = :filiereId and g.annee.id = :anneeId")
    List<Projet> deLaFiliere(@Param("filiereId") Long filiereId, @Param("anneeId") Long anneeId);

    /** Projets de plusieurs filières pour une année, avec sujet et encadrant (avancement, US-31). */
    @Query("select p from Projet p join fetch p.sujet join fetch p.encadrant join fetch p.groupe g"
            + " join fetch g.filiere where g.filiere.id in :filieres and g.annee.id = :anneeId")
    List<Projet> desFilieres(@Param("filieres") Collection<Long> filieres, @Param("anneeId") Long anneeId);

    /** Projets qu'un encadrant suit pendant une année. */
    @Query("select p from Projet p join fetch p.sujet join fetch p.groupe g join fetch g.filiere"
            + " where p.encadrant.id = :encadrantId and g.annee.id = :anneeId")
    List<Projet> encadresPar(@Param("encadrantId") Long encadrantId, @Param("anneeId") Long anneeId);

    /** Nombre de projets de chaque filière : [filiereId, projets]. */
    @Query("select p.groupe.filiere.id, count(p) from Projet p where p.groupe.annee.id = :anneeId"
            + " group by p.groupe.filiere.id")
    List<Object[]> parFiliere(@Param("anneeId") Long anneeId);

    /** Les filières qui ont au moins un projet dans cet état pendant l'année (US-54). */
    @Query("select distinct f from Projet p join p.groupe g join g.filiere f"
            + " where g.annee.id = :anneeId and p.etat = :etat order by f.code")
    List<Filiere> filieres(@Param("anneeId") Long anneeId, @Param("etat") EtatProjet etat);

    /** Nombre de projets que suit chaque encadrant, toutes filières : [encadrantId, projets] (US-36). */
    @Query("select p.encadrant.id, count(p) from Projet p where p.groupe.annee.id = :anneeId"
            + " group by p.encadrant.id")
    List<Object[]> parEncadrant(@Param("anneeId") Long anneeId);

    /** Vrai si le groupe a déposé au moins un livrable pour ce projet (US-27). */
    @Query("select count(l) > 0 from Livrable l where l.projet.id = :projetId")
    boolean aDesLivrables(@Param("projetId") Long projetId);
}
