package td.insta.pfe.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Choix du mot de passe par lien envoyé par e-mail (US-09, BF-25) : activation d'un
 * compte créé par l'administration et réinitialisation d'un mot de passe oublié.
 */
@Service
@Transactional
public class MotDePasseService {

    static final Duration DUREE_REINITIALISATION = Duration.ofHours(1);
    static final Duration DUREE_ACTIVATION = Duration.ofHours(72);
    static final int LONGUEUR_MIN = 10;
    static final String LIEN_INVALIDE = "Ce lien n'est plus valable. Demandez-en un nouveau.";

    private static final SecureRandom ALEA = new SecureRandom();

    private final UtilisateurRepository utilisateurs;
    private final JetonMotDePasseRepository jetons;
    private final PasswordEncoder encodeur;
    private final ApplicationEventPublisher evenements;

    public MotDePasseService(UtilisateurRepository utilisateurs, JetonMotDePasseRepository jetons,
            PasswordEncoder encodeur, ApplicationEventPublisher evenements) {
        this.utilisateurs = utilisateurs;
        this.jetons = jetons;
        this.encodeur = encodeur;
        this.evenements = evenements;
    }

    /**
     * Mot de passe oublié. Ne dit jamais si l'adresse existe : la réponse est la même,
     * et un e-mail n'est envoyé qu'à un compte actif.
     */
    public void demanderReinitialisation(String email) {
        utilisateurs.findByEmail(Utilisateur.normaliserEmail(email))
                .filter(Utilisateur::isActif)
                .ifPresent(u -> emettre(u, JetonMotDePasse.Type.REINITIALISATION));
    }

    /** Invitation à choisir son mot de passe, envoyée à la création d'un compte. */
    public void inviter(Utilisateur u) {
        emettre(u, JetonMotDePasse.Type.ACTIVATION);
    }

    /** Vérifie le jeton et enregistre le nouveau mot de passe ; le jeton ne resservira pas. */
    public void definir(String jeton, String nouveauMotDePasse) {
        verifierRobustesse(nouveauMotDePasse);
        Instant maintenant = Instant.now();
        JetonMotDePasse j = jetons.findByEmpreinte(empreinte(jeton))
                .filter(x -> x.estValide(maintenant) && x.getUtilisateur().isActif())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, LIEN_INVALIDE));
        Utilisateur u = j.getUtilisateur();
        u.changerMotDePasse(encodeur.encode(nouveauMotDePasse));
        jetons.invaliderPour(u.getId(), maintenant);
    }

    // ---------- Outils ----------

    private void emettre(Utilisateur u, JetonMotDePasse.Type type) {
        Instant maintenant = Instant.now();
        jetons.invaliderPour(u.getId(), maintenant);
        byte[] octets = new byte[32];
        ALEA.nextBytes(octets);
        String jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        Duration duree = type == JetonMotDePasse.Type.ACTIVATION ? DUREE_ACTIVATION : DUREE_REINITIALISATION;
        jetons.save(new JetonMotDePasse(u, empreinte(jeton), type, maintenant.plus(duree)));
        evenements.publishEvent(new CourrielJeton(u.getEmail(), u.getPrenom(), type, jeton));
    }

    static void verifierRobustesse(String motDePasse) {
        boolean lettre = motDePasse.chars().anyMatch(Character::isLetter);
        boolean chiffre = motDePasse.chars().anyMatch(Character::isDigit);
        if (motDePasse.length() < LONGUEUR_MIN || !lettre || !chiffre) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le mot de passe doit contenir au moins " + LONGUEUR_MIN
                            + " caractères, dont une lettre et un chiffre.");
        }
    }

    static String empreinte(String jeton) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(jeton.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /** Publié à l'émission d'un jeton ; voir {@link CourrielsMotDePasse}. */
    public record CourrielJeton(String email, String prenom, JetonMotDePasse.Type type, String jeton) {
    }
}
