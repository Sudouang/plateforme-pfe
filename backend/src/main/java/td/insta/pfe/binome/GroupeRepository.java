package td.insta.pfe.binome;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GroupeRepository extends JpaRepository<Groupe, Long> {

    /** Groupe de l'étudiant pour cette année, s'il en a un. */
    @Query("select m.groupe from MembreGroupe m where m.etudiant.id = :etudiantId and m.annee.id = :anneeId")
    Optional<Groupe> deLEtudiant(@Param("etudiantId") Long etudiantId, @Param("anneeId") Long anneeId);

    /** Étudiants déjà en binôme complet cette année : on ne peut plus les inviter. */
    @Query("select m.etudiant.id from MembreGroupe m where m.annee.id = :anneeId and size(m.groupe.membres) >= "
            + Groupe.TAILLE_MAX)
    List<Long> etudiantsEnBinomeComplet(@Param("anneeId") Long anneeId);
}
