package td.insta.pfe.config;

import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.DispatcherType;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Configuration de sécurité (US-08).
 * <p>
 * API sans état : chaque requête porte un jeton JWT dans l'en-tête {@code Authorization}.
 * Le jeton est signé en HS256 avec le secret {@code app.jwt.secret} (variable JWT_SECRET)
 * et contient le rôle de l'utilisateur, converti en autorité {@code ROLE_<rôle>}.
 */
@Configuration
public class SecurityConfig {

    private static final int LONGUEUR_MIN_SECRET = 32; // 256 bits, exigé par HS256

    /** Rôles qui proposent des sujets et suivent les leurs (US-14 à US-16, US-19). */
    private static final String[] AUTEURS_SUJETS = {"ENSEIGNANT", "RESPONSABLE", "ENCADRANT_EXTERNE"};

    /*
     * CSRF désactivé volontairement (règle Sonar java:S4502 examinée) : une attaque CSRF
     * exploite un cookie de session envoyé automatiquement par le navigateur. Cette API
     * n'en crée aucun (STATELESS) et s'authentifie par un jeton JWT placé dans l'en-tête
     * Authorization, que le navigateur n'ajoute jamais de lui-même.
     */
    @SuppressWarnings("java:S4502")
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // US-32 : la suite d'un flux SSE déjà authentifié passe par un dispatch ASYNC.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info", "/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/connexion",
                                "/api/auth/mot-de-passe-oublie", "/api/auth/mot-de-passe").permitAll()
                        // L'année active s'affiche sur la page de connexion (US-13).
                        .requestMatchers(HttpMethod.GET, "/api/annees/active").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMINISTRATEUR")
                        // Sujets : proposés, modifiés et retirés par enseignants, responsables (US-14, US-15)
                        // et encadrants externes (US-19).
                        .requestMatchers(HttpMethod.POST, "/api/sujets").hasAnyRole(AUTEURS_SUJETS)
                        .requestMatchers(HttpMethod.PUT, "/api/sujets/*").hasAnyRole(AUTEURS_SUJETS)
                        .requestMatchers(HttpMethod.DELETE, "/api/sujets/*").hasAnyRole(AUTEURS_SUJETS)
                        // US-18 : import et export des sujets par le responsable de filière.
                        .requestMatchers("/api/sujets/export/**", "/api/sujets/import", "/api/sujets/import/**")
                                .hasRole("RESPONSABLE")
                        // US-17 : catalogue des sujets validés (l'encadrant externe n'y a pas accès).
                        .requestMatchers(HttpMethod.GET, "/api/sujets/catalogue")
                                .hasAnyRole("ETUDIANT", "ENSEIGNANT", "RESPONSABLE", "ADMINISTRATEUR")
                        // US-16 : l'auteur soumet ; le responsable de filière valide ou refuse.
                        .requestMatchers(HttpMethod.POST, "/api/sujets/*/soumission").hasAnyRole(AUTEURS_SUJETS)
                        .requestMatchers("/api/sujets/a-valider", "/api/sujets/*/validation", "/api/sujets/*/refus",
                                // US-57 : les sujets à comparer avant de décider.
                                "/api/sujets/*/proches")
                                .hasRole("RESPONSABLE")
                        .requestMatchers("/api/sujets/mes-sujets", "/api/sujets/domaines").hasAnyRole(AUTEURS_SUJETS)
                        // US-20 : chaque étudiant forme son binôme.
                        .requestMatchers("/api/binome", "/api/binome/**").hasRole("ETUDIANT")
                        .requestMatchers("/api/regles-binome", "/api/regles-binome/**")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        .requestMatchers("/api/voeux", "/api/voeux/**").hasRole("ETUDIANT")
                        .requestMatchers("/api/calendrier-voeux", "/api/calendrier-voeux/**")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-23 : moyennes et affectation automatique, par filière.
                        .requestMatchers("/api/moyennes/**", "/api/affectations", "/api/affectations/**")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-80 : reprise d'un projet non soutenu, par filière.
                        .requestMatchers("/api/reprises", "/api/reprises/**")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-39 : période et créneaux des soutenances, par filière.
                        .requestMatchers("/api/soutenances/periodes", "/api/soutenances/periodes/**")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-41 : planning des soutenances, par filière ; US-75 : ses jurés autorisés ;
                        // US-78 : envoi des convocations d'un planning publié ; US-46 : son export en PDF.
                        .requestMatchers("/api/plannings", "/api/plannings/**")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-48 : chacun consulte ses propres soutenances publiées (H-29) ; pas l'administrateur.
                        .requestMatchers("/api/soutenances/mes-soutenances")
                                .hasAnyRole("ETUDIANT", "ENSEIGNANT", "RESPONSABLE", "ENCADRANT_EXTERNE")
                        // US-54 : l'étudiant relit ses soutenances des années précédentes.
                        .requestMatchers("/api/soutenances/mes-soutenances/annees-precedentes").hasRole("ETUDIANT")
                        // US-53 : l'étudiant lit ses propres résultats publiés, d'après son jeton.
                        .requestMatchers("/api/soutenances/mes-resultats").hasRole("ETUDIANT")
                        // US-50 : un membre du jury note ; l'encadrant externe invité ne note pas (H-32).
                        .requestMatchers("/api/soutenances/*/mes-notes").hasAnyRole("ENSEIGNANT", "RESPONSABLE")
                        // US-51 : procès-verbal en PDF, pour ceux qui ont la page des résultats.
                        .requestMatchers("/api/soutenances/*/proces-verbal")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-52 : validation des notes et son annulation, sauf pour qui siège (vérifié par le service).
                        .requestMatchers("/api/soutenances/*/validation", "/api/soutenances/*/validation/annulation")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-40 : chacun saisit ses propres disponibilités (H-14).
                        .requestMatchers("/api/soutenances/disponibilites")
                                .hasAnyRole("ENSEIGNANT", "RESPONSABLE", "ENCADRANT_EXTERNE")
                        // US-74 : seuls enseignants et responsables saisissent leurs spécialités (H-19).
                        .requestMatchers("/api/profil/specialites", "/api/profil/specialites/**")
                                .hasAnyRole("ENSEIGNANT", "RESPONSABLE")
                        // US-26 : jalons définis par filière, suivis par étudiants et encadrants.
                        .requestMatchers(HttpMethod.GET, "/api/jalons/mes-jalons")
                                .hasAnyRole("ETUDIANT", "ENSEIGNANT", "RESPONSABLE", "ENCADRANT_EXTERNE")
                        .requestMatchers("/api/jalons", "/api/jalons/**").hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-27 : dépôt des livrables par l'étudiant ; téléchargement vérifié par le service.
                        .requestMatchers(HttpMethod.POST, "/api/livrables/jalons/*").hasRole("ETUDIANT")
                        // US-29 : relecture par l'encadrant du projet, vérifié par le service.
                        .requestMatchers(HttpMethod.PUT, "/api/livrables/*/relecture").hasAnyRole(AUTEURS_SUJETS)
                        // US-30 : réunions du groupe et de son encadrant, vérifié par le service.
                        .requestMatchers("/api/reunions", "/api/reunions/**")
                                .hasAnyRole("ETUDIANT", "ENSEIGNANT", "RESPONSABLE", "ENCADRANT_EXTERNE")
                        // US-31 : avancement des projets de chaque filière.
                        .requestMatchers("/api/avancement").hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-36 : tableau de bord statistique de chaque filière.
                        .requestMatchers("/api/statistiques").hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-49 : grille d'évaluation, par filière.
                        // US-51 : avancement de la notation et note finale (H-38).
                        // US-52 : publication des résultats, par filière.
                        .requestMatchers("/api/filieres/grilles-evaluation", "/api/filieres/*/grille-evaluation",
                                "/api/filieres/resultats", "/api/filieres/*/publication-resultats")
                                .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        // US-34 : tableau de bord de l'étudiant.
                        .requestMatchers("/api/tableau-de-bord/etudiant").hasRole("ETUDIANT")
                        // US-35 : tableau de bord de l'encadrant.
                        .requestMatchers("/api/tableau-de-bord/encadrant").hasAnyRole(AUTEURS_SUJETS)
                        // US-37 : tableau de bord d'utilisation de l'administrateur.
                        .requestMatchers("/api/tableau-de-bord/administrateur").hasRole("ADMINISTRATEUR")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(convertisseurDeRoles()))
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .exceptionHandling(e -> e.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .build();
    }

    /** Le claim « role » (par exemple ETUDIANT) devient l'autorité ROLE_ETUDIANT. */
    private static JwtAuthenticationConverter convertisseurDeRoles() {
        JwtGrantedAuthoritiesConverter autorites = new JwtGrantedAuthoritiesConverter();
        autorites.setAuthoritiesClaimName("role");
        autorites.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter convertisseur = new JwtAuthenticationConverter();
        convertisseur.setJwtGrantedAuthoritiesConverter(autorites);
        return convertisseur;
    }

    @Bean
    SecretKey cleJwt(@Value("${app.jwt.secret}") String secret) {
        byte[] octets = secret.getBytes(StandardCharsets.UTF_8);
        if (octets.length < LONGUEUR_MIN_SECRET) {
            throw new IllegalStateException(
                    "JWT_SECRET doit contenir au moins " + LONGUEUR_MIN_SECRET + " caractères.");
        }
        return new SecretKeySpec(octets, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey cle) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(cle));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey cle) {
        return NimbusJwtDecoder.withSecretKey(cle).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /** Hachage des mots de passe (BNF-01). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Autorise le frontend Angular à appeler l'API depuis son origine. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.origines-autorisees}") List<String> origines) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origines);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
