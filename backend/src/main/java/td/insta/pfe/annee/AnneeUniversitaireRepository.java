package td.insta.pfe.annee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface AnneeUniversitaireRepository extends JpaRepository<AnneeUniversitaire, Long> {

    Optional<AnneeUniversitaire> findByActiveTrue();

    /**
     * L'année, verrouillée jusqu'à la fin de la transaction : deux affectations lancées en même
     * temps ne se partagent pas les mêmes places d'encadrement (US-23).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AnneeUniversitaire a where a.id = :id")
    Optional<AnneeUniversitaire> verrouiller(@Param("id") Long id);

    /**
     * Toutes les années, verrouillées dans le même ordre : deux activations ou un archivage simultanés
     * s'attendent au lieu de se bloquer l'un l'autre (US-54).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AnneeUniversitaire a order by a.id")
    List<AnneeUniversitaire> verrouillerToutes();

    List<AnneeUniversitaire> findAllByOrderByDateDebutDesc();

    boolean existsByLibelle(String libelle);

    boolean existsByLibelleAndIdNot(String libelle, Long id);

    /** Une autre année dont la période recouvre [debut, fin] ; {@code id} = l'année modifiée, ou -1. */
    @Query("""
            select a from AnneeUniversitaire a
            where a.id <> :id and a.dateDebut <= :fin and a.dateFin >= :debut
            order by a.dateDebut""")
    List<AnneeUniversitaire> chevauchant(@Param("id") Long id, @Param("debut") LocalDate debut,
            @Param("fin") LocalDate fin);
}
