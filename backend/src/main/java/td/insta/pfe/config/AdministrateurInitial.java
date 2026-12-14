package td.insta.pfe.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Crée le premier compte administrateur au démarrage, à partir des variables
 * ADMIN_EMAIL et ADMIN_PASSWORD, tant qu'aucun administrateur n'existe.
 * Sans ces variables, rien n'est créé.
 */
@Component
public class AdministrateurInitial implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdministrateurInitial.class);
    static final int LONGUEUR_MIN_MOT_DE_PASSE = 12;

    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder encodeur;
    private final String email;
    private final String motDePasse;

    public AdministrateurInitial(UtilisateurRepository utilisateurs, PasswordEncoder encodeur,
            @Value("${app.admin-initial.email:}") String email,
            @Value("${app.admin-initial.mot-de-passe:}") String motDePasse) {
        this.utilisateurs = utilisateurs;
        this.encodeur = encodeur;
        this.email = email;
        this.motDePasse = motDePasse;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() || motDePasse.isBlank() || utilisateurs.existsByRole(Role.ADMINISTRATEUR)) {
            return;
        }
        if (motDePasse.length() < LONGUEUR_MIN_MOT_DE_PASSE) {
            LOG.warn("Administrateur initial non créé : ADMIN_PASSWORD doit contenir au moins {} caractères.",
                    LONGUEUR_MIN_MOT_DE_PASSE);
            return;
        }
        utilisateurs.save(new Utilisateur("Administrateur", "Principal", email,
                encodeur.encode(motDePasse), Role.ADMINISTRATEUR));
        LOG.info("Compte administrateur initial créé.");
    }
}
