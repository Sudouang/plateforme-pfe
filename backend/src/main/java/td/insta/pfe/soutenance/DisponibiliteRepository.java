package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DisponibiliteRepository extends JpaRepository<Disponibilite, Long> {

    List<Disponibilite> findByUtilisateurIdAndAnneeIdOrderByDateAscHeureDebutAsc(Long utilisateurId, Long anneeId);

    /** Toutes les plages de l'année, pour le planning (C-05). */
    List<Disponibilite> findByAnneeId(Long anneeId);

    /** Exécutée tout de suite : les nouvelles plages peuvent reprendre les mêmes heures. */
    @Modifying(flushAutomatically = true)
    @Query("delete from Disponibilite d where d.utilisateur.id = :utilisateurId and d.annee.id = :anneeId"
            + " and d.date in :jours")
    void supprimerLesJours(Long utilisateurId, Long anneeId, Collection<LocalDate> jours);
}
