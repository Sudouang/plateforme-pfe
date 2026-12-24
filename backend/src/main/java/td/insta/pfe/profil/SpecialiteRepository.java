package td.insta.pfe.profil;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpecialiteRepository extends JpaRepository<Specialite, Long> {

    List<Specialite> findByUtilisateurId(Long utilisateurId);

    /** Exécutée tout de suite, pour que les nouvelles lignes ne heurtent pas l'unicité des anciennes. */
    @Modifying(flushAutomatically = true)
    @Query("delete from Specialite s where s.utilisateur.id = :utilisateurId")
    void supprimerDe(@Param("utilisateurId") Long utilisateurId);
}
