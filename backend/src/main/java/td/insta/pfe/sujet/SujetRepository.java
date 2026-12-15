package td.insta.pfe.sujet;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SujetRepository extends JpaRepository<Sujet, Long> {

    /** Les sujets d'un enseignant, les plus récemment modifiés d'abord. */
    @EntityGraph(attributePaths = {"annee", "filieres"})
    List<Sujet> findByAuteurIdOrderByDateModificationDesc(Long auteurId);

    @EntityGraph(attributePaths = {"auteur", "annee", "decideur", "filieres", "filieres.departement",
            "filieres.responsable"})
    Optional<Sujet> findWithDetailsById(Long id);

    /**
     * Sujets soumis qui visent au moins une filière dont l'utilisateur est le responsable
     * (US-16), les plus anciennes soumissions d'abord.
     */
    @EntityGraph(attributePaths = {"auteur", "annee", "filieres"})
    @Query("""
            select distinct s from Sujet s join s.filieres f
            where s.statut = td.insta.pfe.sujet.StatutSujet.SOUMIS and f.responsable.id = :responsableId
            order by s.dateSoumission, s.id""")
    List<Sujet> aValider(@Param("responsableId") Long responsableId);

    /**
     * Catalogue (US-17) : sujets validés d'une année, limités à une filière quand elle est donnée
     * (celle de l'étudiant connecté).
     */
    @EntityGraph(attributePaths = {"auteur", "filieres", "technologies"})
    @Query("""
            select distinct s from Sujet s join s.filieres f
            where s.annee.id = :anneeId and s.statut = td.insta.pfe.sujet.StatutSujet.VALIDE
              and (:filiereId is null or f.id = :filiereId)""")
    List<Sujet> catalogue(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);

    /** Domaines déjà employés, pour l'aide à la saisie. */
    @Query("select distinct s.domaine from Sujet s order by s.domaine")
    List<String> domaines();
}
