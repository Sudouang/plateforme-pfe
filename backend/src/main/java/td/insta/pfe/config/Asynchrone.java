package td.insta.pfe.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Active les méthodes {@code @Async}. Elles s'exécutent sur l'exécuteur fourni par Spring Boot
 * ({@code spring.task.execution.*}). Sert aux envois d'e-mails : un import de 60 étudiants ne
 * doit pas attendre 60 échanges SMTP avant de répondre.
 */
@Configuration
@EnableAsync
public class Asynchrone {
}
