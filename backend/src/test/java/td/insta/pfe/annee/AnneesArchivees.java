package td.insta.pfe.annee;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.EntityManager;
import td.insta.pfe.utilisateur.Utilisateur;

/** Archive une année, ou change l'année active, au milieu d'un test qui tourne dans une seule transaction (US-54). */
public final class AnneesArchivees {

    /** Le message que reçoit toute écriture refusée, après le libellé de l'année. */
    public static final String REFUS = " est archivée : ses données ne se modifient plus.";

    /** Le message que reçoit une action réservée à l'année active, après le libellé de l'année. */
    public static final String NON_ACTIVE = " n'est pas active : ses sujets et ses plannings ne se modifient pas. "
            + "Si c'est nécessaire, demandez à l'administrateur de la rendre active.";

    private AnneesArchivees() {
    }

    public static void archiver(EntityManager em, JdbcTemplate jdbc, AnneeUniversitaire annee, Utilisateur auteur) {
        em.flush();
        em.clear();
        jdbc.update("update annee_universitaire set active = null, archivee_le = current_timestamp,"
                + " archivee_par_id = ? where id = ?", auteur.getId(), annee.getId());
        oublier();
    }

    /** L'année n'est plus l'année active, ou le redevient. */
    public static void rendreActive(EntityManager em, JdbcTemplate jdbc, AnneeUniversitaire annee, boolean active) {
        em.flush();
        em.clear();
        jdbc.update("update annee_universitaire set active = ? where id = ?", active ? Boolean.TRUE : null,
                annee.getId());
        oublier();
    }

    private static void oublier() {
        // La garde ne relit pas l'année dans une même transaction ; en production, la requête suivante la relit.
        List.copyOf(TransactionSynchronizationManager.getResourceMap().keySet()).stream()
                .filter(GardeAnnee.class::isInstance).forEach(TransactionSynchronizationManager::unbindResource);
    }
}
