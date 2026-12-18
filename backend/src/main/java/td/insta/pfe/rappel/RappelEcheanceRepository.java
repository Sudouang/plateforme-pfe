package td.insta.pfe.rappel;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RappelEcheanceRepository extends JpaRepository<RappelEcheance, Long> {

    boolean existsByJalonIdAndEtudiantId(Long jalonId, Long etudiantId);
}
