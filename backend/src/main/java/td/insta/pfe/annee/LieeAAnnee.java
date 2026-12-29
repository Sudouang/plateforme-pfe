package td.insta.pfe.annee;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Entité rattachée à une année universitaire (US-54) : {@link GardeAnnee} refuse de l'écrire quand son
 * année est archivée. La valeur est la propriété qui mène à l'année : l'année elle-même, son identifiant,
 * ou une autre entité rattachée, par exemple {@code "planning"} pour une soutenance.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface LieeAAnnee {

    String value();
}
