package td.insta.pfe.voeu;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ListeVoeuxRepository extends JpaRepository<ListeVoeux, Long> {

    Optional<ListeVoeux> findByGroupeId(Long groupeId);

    /** Listes des groupes d'une filière pour l'année, avec leurs vœux : l'entrée de l'affectation (US-23). */
    @EntityGraph(attributePaths = {"groupe", "voeux"})
    @Query("""
            select distinct l from ListeVoeux l
            where l.groupe.filiere.id = :filiereId and l.groupe.annee.id = :anneeId""")
    List<ListeVoeux> deLaFiliere(@Param("filiereId") Long filiereId, @Param("anneeId") Long anneeId);

    /** Vœux des groupes de ces filières pour une année : [filiereId, domaine du sujet, rang] (US-36). */
    @Query("""
            select l.groupe.filiere.id, v.sujet.domaine, v.rang from ListeVoeux l join l.voeux v
            where l.groupe.annee.id = :anneeId and l.groupe.filiere.id in :filieres""")
    List<Object[]> voeuxParDomaine(@Param("anneeId") Long anneeId, @Param("filieres") Collection<Long> filieres);

    /** Nombre de groupes ayant au moins un vœu, par filière, pour cette année : [filiereId, nombre]. */
    @Query("""
            select l.groupe.filiere.id, count(l) from ListeVoeux l
            where l.groupe.annee.id = :anneeId and size(l.voeux) > 0
            group by l.groupe.filiere.id""")
    List<Object[]> groupesAvecVoeuxParFiliere(@Param("anneeId") Long anneeId);
}
