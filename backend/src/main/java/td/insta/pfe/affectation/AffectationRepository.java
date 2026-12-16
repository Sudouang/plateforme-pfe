package td.insta.pfe.affectation;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AffectationRepository extends JpaRepository<Affectation, Long> {

    @EntityGraph(attributePaths = {"groupe", "sujet", "sujet.auteur"})
    List<Affectation> findByCampagneIdOrderByOrdre(Long campagneId);

    /** Sujets déjà attribués cette année par l'affectation des autres filières. */
    @Query("""
            select a.sujet.id from Affectation a
            where a.campagne.annee.id = :anneeId and a.campagne.filiere.id <> :filiereId and a.sujet is not null""")
    List<Long> sujetsPrisAilleurs(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);

    /** Projets déjà confiés cette année à chaque encadrant par les autres filières : [encadrantId, nombre]. */
    @Query("""
            select a.sujet.auteur.id, count(a) from Affectation a
            where a.campagne.annee.id = :anneeId and a.campagne.filiere.id <> :filiereId and a.sujet is not null
            group by a.sujet.auteur.id""")
    List<Object[]> encadrementsAilleurs(@Param("anneeId") Long anneeId, @Param("filiereId") Long filiereId);

    /** Groupes affectés et non affectés par campagne de l'année : [campagneId, affectés, total]. */
    @Query("""
            select a.campagne.id, sum(case when a.sujet is null then 0L else 1L end), count(a) from Affectation a
            where a.campagne.annee.id = :anneeId group by a.campagne.id""")
    List<Object[]> bilans(@Param("anneeId") Long anneeId);
}
