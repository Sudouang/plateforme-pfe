package td.insta.pfe.annee;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Entité qui ne dépend d'aucune année (US-54) : compte, structure, salle, notification. Elle reste
 * modifiable après un archivage. Chaque entité porte cette annotation ou {@link LieeAAnnee}, sinon
 * l'application ne démarre pas.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface HorsAnnee {
}
