package td.insta.pfe.affectation;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AffectationRepository extends JpaRepository<Affectation, Long> {

    @EntityGraph(attributePaths = {"groupe", "sujet", "sujet.auteur"})
    List<Affectation> findByCampagneIdOrderByOrdre(Long campagneId);

    @EntityGraph(attributePaths = {"groupe", "sujet", "sujet.auteur", "campagne"})
    Optional<Affectation> findByCampagneIdAndGroupeId(Long campagneId, Long groupeId);

    /** Vrai si un autre groupe a déjà ce sujet. */
    boolean existsBySujetIdAndIdNot(Long sujetId, Long id);

    /** Sujets déjà attribués cette année par l'affectation des autres filières. */
    @Query("""
            select a.sujet.id from Affectation a
            where a.campagne.annee.id = :anneeId and a.campagne.filiere.id <> :filiereId and a.sujet is not null""")
    List<Long> sujetsPrisAilleurs(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);

    /** Sujets attribués cette année, toutes filières. */
    @Query("select a.sujet.id from Affectation a where a.campagne.annee.id = :anneeId and a.sujet is not null")
    List<Long> sujetsPris(@Param("anneeId") Long anneeId);

    /** Projets déjà confiés cette année à chaque encadrant par les autres filières : [encadrantId, nombre]. */
    @Query("""
            select a.sujet.auteur.id, count(a) from Affectation a
            where a.campagne.annee.id = :anneeId and a.campagne.filiere.id <> :filiereId and a.sujet is not null
            group by a.sujet.auteur.id""")
    List<Object[]> encadrementsAilleurs(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);

    /** Projets confiés cette année à chaque encadrant, toutes filières : [encadrantId, nombre]. */
    @Query("""
            select a.sujet.auteur.id, count(a) from Affectation a
            where a.campagne.annee.id = :anneeId and a.sujet is not null
            group by a.sujet.auteur.id""")
    List<Object[]> encadrements(@Param("anneeId") Long anneeId);

    /** Groupes affectés et non affectés par campagne de l'année : [campagneId, affectés, total]. */
    @Query("""
            select a.campagne.id, sum(case when a.sujet is null then 0L else 1L end), count(a) from Affectation a
            where a.campagne.annee.id = :anneeId group by a.campagne.id""")
    List<Object[]> bilans(@Param("anneeId") Long anneeId);
}
