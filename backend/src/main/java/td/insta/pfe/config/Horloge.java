package td.insta.pfe.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * L'horloge du serveur, injectable pour que les tests fixent l'heure (US-79 : le retrait d'une
 * publication est refusé dès le début de la première soutenance).
 */
@Configuration
class Horloge {

    @Bean
    Clock horlogeSysteme() {
        return Clock.systemUTC();
    }
}
