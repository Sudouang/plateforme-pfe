package td.insta.pfe.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Active les tâches {@code @Scheduled} : purge nocturne des notifications lues et entretien des
 * flux SSE (US-32).
 */
@Configuration
@EnableScheduling
public class Planification {
}
