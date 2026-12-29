package td.insta.pfe.annee;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.hibernate.Timeouts;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.AbstractCollectionEvent;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PreCollectionRecreateEvent;
import org.hibernate.event.spi.PreCollectionRecreateEventListener;
import org.hibernate.event.spi.PreCollectionRemoveEvent;
import org.hibernate.event.spi.PreCollectionRemoveEventListener;
import org.hibernate.event.spi.PreCollectionUpdateEvent;
import org.hibernate.event.spi.PreCollectionUpdateEventListener;
import org.hibernate.event.spi.PreDeleteEvent;
import org.hibernate.event.spi.PreDeleteEventListener;
import org.hibernate.event.spi.PreInsertEvent;
import org.hibernate.event.spi.PreInsertEventListener;
import org.hibernate.event.spi.PreUpdateEvent;
import org.hibernate.event.spi.PreUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.type.ComponentType;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;

/**
 * Refuse toute écriture sur une année archivée (US-54), à un seul endroit : Hibernate l'appelle juste
 * avant chaque insertion, modification ou suppression, y compris pour les tables de liaison. Une action
 * ajoutée plus tard est donc contrôlée sans que personne y pense.
 *
 * <p>La garde lit l'année en SQL, sans charger d'entité pendant l'écriture, et pose un verrou partagé sur
 * sa ligne jusqu'à la fin de la transaction. Les écritures ne se gênent pas entre elles ; l'archivage,
 * qui prend le verrou exclusif, attend celles déjà commencées, et les suivantes voient l'année archivée.
 * Un long calcul ne tient pas ce verrou : il n'est pris qu'à l'enregistrement.
 *
 * <p>Une suppression ou une modification groupée ({@code @Modifying}) ne passe pas par ces événements :
 * le service appelle {@link #exiger(Long)} avant. Une modification faite à la main dans la base n'est pas
 * contrôlée.
 */
@Component
public class GardeAnnee implements PreInsertEventListener, PreUpdateEventListener, PreDeleteEventListener,
        PreCollectionRecreateEventListener, PreCollectionUpdateEventListener, PreCollectionRemoveEventListener {

    private static final String LIRE = "select a.id, a.libelle, a.active, a.archivee_le"
            + " from annee_universitaire a where a.id = ";

    /** Comment lire l'année : la propriété à suivre et la requête, dont le paramètre est la valeur suivie. */
    private record Chemin(String propriete, String requete) {
    }

    private final EntityManager entityManager;
    private final SessionFactoryImplementor fabrique;
    /** Verrou partagé de la base : « for share » sur PostgreSQL ; H2, sans équivalent, prend l'exclusif. */
    private final String verrou;
    private final Map<Class<?>, Chemin> chemins = new HashMap<>();

    public GardeAnnee(EntityManagerFactory emf, EntityManager entityManager) {
        this.entityManager = entityManager;
        this.fabrique = emf.unwrap(SessionFactoryImplementor.class);
        this.verrou = fabrique.getJdbcServices().getDialect().getReadLockString(Timeouts.WAIT_FOREVER);
        for (EntityType<?> type : emf.getMetamodel().getEntities()) {
            Class<?> classe = type.getJavaType();
            LieeAAnnee liee = classe.getAnnotation(LieeAAnnee.class);
            if ((liee == null) == (classe.getAnnotation(HorsAnnee.class) == null)) {
                throw new IllegalStateException(classe.getName()
                        + " doit porter soit @LieeAAnnee, soit @HorsAnnee (US-54).");
            }
            if (liee != null) {
                Class<?> mere = cible(classe);
                chemins.put(classe, new Chemin(liee.value(),
                        LIRE + (mere == null ? "?" : annee(mere, "?")) + verrou));
            }
        }
        EventListenerRegistry registre = fabrique.getEventListenerRegistry();
        registre.appendListeners(EventType.PRE_INSERT, this);
        registre.appendListeners(EventType.PRE_UPDATE, this);
        registre.appendListeners(EventType.PRE_DELETE, this);
        registre.appendListeners(EventType.PRE_COLLECTION_RECREATE, this);
        registre.appendListeners(EventType.PRE_COLLECTION_UPDATE, this);
        registre.appendListeners(EventType.PRE_COLLECTION_REMOVE, this);
    }

    /** L'année de cette entité, en remontant d'une entité mère à la suivante. */
    private String annee(Class<?> classe, String identifiant) {
        EntityPersister persister = persister(classe);
        String valeur = "(select " + persister.getPropertyColumnNames(propriete(classe))[0] + " from "
                + persister.getIdentifierTableName() + " where " + persister.getIdentifierColumnNames()[0] + " = "
                + identifiant + ")";
        Class<?> mere = cible(classe);
        return mere == null ? valeur : annee(mere, valeur);
    }

    /** L'entité rattachée vers laquelle mène la propriété, ou {@code null} si c'est déjà l'année. */
    private Class<?> cible(Class<?> classe) {
        if (persister(classe).getIdentifierType() instanceof ComponentType) {
            return null; // l'identifiant de l'année fait partie de la clé (moyenne d'un étudiant)
        }
        Class<?> type = persister(classe).getPropertyType(propriete(classe)).getReturnedClass();
        return type == Long.class || type == AnneeUniversitaire.class ? null : type;
    }

    private static String propriete(Class<?> classe) {
        LieeAAnnee liee = classe.getAnnotation(LieeAAnnee.class);
        if (liee == null) {
            throw new IllegalStateException(classe.getName() + " ne mène à aucune année (US-54).");
        }
        return liee.value();
    }

    private EntityPersister persister(Class<?> classe) {
        return fabrique.getMappingMetamodel().getEntityDescriptor(classe);
    }

    /**
     * Refuse si l'année est archivée, et la garde ouverte jusqu'à la fin de la transaction. À appeler
     * avant une requête groupée, que Hibernate n'annonce pas.
     */
    public void exiger(Long anneeId) {
        controler(entityManager.unwrap(SharedSessionContractImplementor.class), LIRE + "?" + verrou, anneeId, true);
    }

    /**
     * Refuse si l'année n'est pas l'année active, et la garde active jusqu'à la fin de la transaction :
     * un changement d'année active attend. À appeler par une action qui part d'un identifiant, et non
     * de l'année active.
     */
    public void exigerActive(Long anneeId) {
        exiger(anneeId);
        entityManager.unwrap(SharedSessionContractImplementor.class).doWork(connexion -> {
            try (PreparedStatement p = connexion.prepareStatement(LIRE + "?")) {
                p.setObject(1, anneeId);
                try (ResultSet r = p.executeQuery()) {
                    if (r.next() && !r.getBoolean("active")) {
                        throw new AnneeNonActiveException(r.getString("libelle"));
                    }
                }
            }
        });
    }

    @Override
    public boolean onPreInsert(PreInsertEvent e) {
        controler(e.getSession(), e.getPersister(), e.getId(), e.getState(), true);
        return false;
    }

    @Override
    public boolean onPreUpdate(PreUpdateEvent e) {
        controler(e.getSession(), e.getPersister(), e.getId(), e.getState(), true);
        return false;
    }

    @Override
    public boolean onPreDelete(PreDeleteEvent e) {
        controler(e.getSession(), e.getPersister(), e.getId(), e.getDeletedState(), false);
        return false;
    }

    @Override
    public void onPreRecreateCollection(PreCollectionRecreateEvent e) {
        liaison(e);
    }

    @Override
    public void onPreUpdateCollection(PreCollectionUpdateEvent e) {
        liaison(e);
    }

    @Override
    public void onPreRemoveCollection(PreCollectionRemoveEvent e) {
        liaison(e);
    }

    /** Une table de liaison change sans que l'entité change : l'année est celle de son propriétaire. */
    private void liaison(AbstractCollectionEvent e) {
        Object proprietaire = e.getAffectedOwnerOrNull();
        if (proprietaire != null) {
            EntityPersister persister = e.getSession().getEntityPersister(e.getAffectedOwnerEntityName(), proprietaire);
            controler(e.getSession(), persister, e.getAffectedOwnerIdOrNull(), persister.getValues(proprietaire), false);
        }
    }

    private void controler(SharedSessionContractImplementor session, EntityPersister persister, Object id,
            Object[] etat, boolean exigee) {
        Class<?> classe = persister.getMappedClass();
        if (classe == AnneeUniversitaire.class) {
            // Une année nouvelle n'a pas encore d'identifiant : rien à contrôler.
            if (id != null) {
                controler(session, LIRE + "?" + verrou, id, false);
            }
            return;
        }
        Chemin chemin = chemins.get(classe);
        if (chemin == null) {
            return;
        }
        Object cle;
        if (persister.getIdentifierType() instanceof ComponentType composee) {
            cle = composee.getPropertyValue(id, composee.getPropertyIndex(chemin.propriete()));
        } else {
            Object valeur = etat[persister.getPropertyIndex(chemin.propriete())];
            cle = valeur instanceof Long ? valeur : fabrique.getPersistenceUnitUtil().getIdentifier(valeur);
        }
        controler(session, chemin.requete(), cle, exigee);
    }

    private void controler(SharedSessionContractImplementor session, String requete, Object cle, boolean exigee) {
        if (!dejaVerifie(requete + cle)) {
            session.doWork(connexion -> lire(connexion, requete, cle, exigee));
        }
    }

    private static void lire(Connection connexion, String requete, Object cle, boolean exigee) throws SQLException {
        try (PreparedStatement p = connexion.prepareStatement(requete)) {
            p.setObject(1, cle);
            try (ResultSet r = p.executeQuery()) {
                if (r.next()) {
                    if (r.getObject("archivee_le") != null) {
                        throw new AnneeArchiveeException(r.getString("libelle"));
                    }
                } else if (exigee) {
                    throw new IllegalStateException("Année introuvable pour une écriture (US-54).");
                }
                // Sinon, l'entité mère vient d'être supprimée dans la même transaction : contrôlée à ce moment.
            }
        }
    }

    /** Le verrou tient jusqu'à la fin de la transaction : la même lecture ne se refait pas pour chaque ligne. */
    @SuppressWarnings("unchecked")
    private boolean dejaVerifie(String lecture) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return false;
        }
        Set<String> vues = (Set<String>) TransactionSynchronizationManager.getResource(this);
        if (vues == null) {
            vues = new HashSet<>();
            TransactionSynchronizationManager.bindResource(this, vues);
            TransactionSynchronizationManager.registerSynchronization(new Oubli());
        }
        return !vues.add(lecture);
    }

    /** Oublie les lectures à la fin de la transaction, et les met de côté pendant une transaction imbriquée. */
    private final class Oubli implements TransactionSynchronization {

        private Object suspendues;

        @Override
        public void suspend() {
            suspendues = TransactionSynchronizationManager.unbindResourceIfPossible(GardeAnnee.this);
        }

        @Override
        public void resume() {
            if (suspendues != null) {
                TransactionSynchronizationManager.bindResource(GardeAnnee.this, suspendues);
            }
        }

        @Override
        public void afterCompletion(int statut) {
            TransactionSynchronizationManager.unbindResourceIfPossible(GardeAnnee.this);
        }
    }
}
