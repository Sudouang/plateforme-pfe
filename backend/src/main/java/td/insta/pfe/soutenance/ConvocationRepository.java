package td.insta.pfe.soutenance;

import org.springframework.data.jpa.repository.JpaRepository;

/** Personnes convoquées (US-78). */
public interface ConvocationRepository extends JpaRepository<Convocation, Long> {
}
