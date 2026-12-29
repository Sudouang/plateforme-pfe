package td.insta.pfe.sujet;

import java.util.Collection;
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
     * (US-16), les plus anciennes soumissions d'abord. Seulement l'année active : aucune décision
     * n'est possible sur une autre (US-54).
     */
    @EntityGraph(attributePaths = {"auteur", "annee", "filieres"})
    @Query("""
            select distinct s from Sujet s join s.filieres f
            where s.statut = td.insta.pfe.sujet.StatutSujet.SOUMIS and s.annee.active = true
              and f.responsable.id = :responsableId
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

    /**
     * Sujets non brouillons d'une année qui visent au moins une de ces filières : l'export Excel
     * du responsable (US-18).
     */
    @EntityGraph(attributePaths = {"auteur", "decideur", "filieres", "technologies"})
    @Query("""
            select distinct s from Sujet s join s.filieres f
            where s.annee.id = :anneeId and s.statut <> td.insta.pfe.sujet.StatutSujet.BROUILLON
              and f.id in :filiereIds""")
    List<Sujet> deFilieres(@Param("anneeId") Long anneeId, @Param("filiereIds") Collection<Long> filiereIds);

    /** Titres déjà employés par cet enseignant cette année, pour repérer les doublons à l'import. */
    @Query("select lower(s.titre) from Sujet s where s.annee.id = :anneeId and s.auteur.id = :auteurId")
    List<String> titresDe(@Param("anneeId") Long anneeId, @Param("auteurId") Long auteurId);

    /** US-54 : les sujets d'une année dans cet état. */
    List<Sujet> findByAnneeIdAndStatutOrderByTitreAscIdAsc(Long anneeId, StatutSujet statut);

    /** Domaines déjà employés, pour l'aide à la saisie. */
    @Query("select distinct s.domaine from Sujet s order by s.domaine")
    List<String> domaines();
}
