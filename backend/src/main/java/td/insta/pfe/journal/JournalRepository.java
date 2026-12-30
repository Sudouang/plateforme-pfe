package td.insta.pfe.journal;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Ajouter et lire, rien d'autre : ce dépôt n'offre volontairement ni modification ni suppression (US-55). */
interface JournalRepository extends Repository<LigneJournal, Long> {

    LigneJournal save(LigneJournal ligne);

    /** Une année, avec ou sans type d'action ; l'auteur est lu dans la même requête. */
    @EntityGraph(attributePaths = "auteur")
    @Query("""
            select l from LigneJournal l
            where l.annee.id = :anneeId and (:action is null or l.action = :action)
            order by l.date desc, l.id desc
            """)
    Page<LigneJournal> lire(Long anneeId, ActionJournal action, Pageable page);

    @Query("select o.ouvertLe from OuvertureJournal o")
    Instant ouvertLe();
}
