package td.insta.pfe.soutenance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Retraits de publication (US-79), lus par filière et année. */
public interface RetraitPublicationRepository extends JpaRepository<RetraitPublication, Long> {

    List<RetraitPublication> findByFiliereIdAndAnneeIdOrderByRetireLeDesc(Long filiereId, Long anneeId);
}
