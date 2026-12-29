package td.insta.pfe.annee;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.EntityManager;
import td.insta.pfe.utilisateur.Utilisateur;

/** Archive une année au milieu d'un test qui tourne dans une seule transaction (US-54). */
public final class AnneesArchivees {

    /** Le message que reçoit toute écriture refusée, après le libellé de l'année. */
    public static final String REFUS = " est archivée : ses données ne se modifient plus.";

    private AnneesArchivees() {
    }

    public static void archiver(EntityManager em, JdbcTemplate jdbc, AnneeUniversitaire annee, Utilisateur auteur) {
        em.flush();
        em.clear();
        jdbc.update("update annee_universitaire set active = null, archivee_le = current_timestamp,"
                + " archivee_par_id = ? where id = ?", auteur.getId(), annee.getId());
        // La garde ne relit pas l'année dans une même transaction ; en production, la requête suivante la relit.
        List.copyOf(TransactionSynchronizationManager.getResourceMap().keySet()).stream()
                .filter(GardeAnnee.class::isInstance).forEach(TransactionSynchronizationManager::unbindResource);
    }
}
