package td.insta.pfe.auth;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import td.insta.pfe.utilisateur.Utilisateur;

/** Délivre les jetons JWT signés après une connexion réussie (US-08). */
@Service
public class JetonService {

    static final String EMETTEUR = "plateforme-pfe-insta";
    static final String CLAIM_ROLE = "role";

    private final JwtEncoder encodeur;
    private final Duration duree;

    public JetonService(JwtEncoder encodeur, @Value("${app.jwt.duree:PT8H}") Duration duree) {
        this.encodeur = encodeur;
        this.duree = duree;
    }

    public Jeton delivrer(Utilisateur utilisateur) {
        Instant maintenant = Instant.now();
        Instant expiration = maintenant.plus(duree);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMETTEUR)
                .subject(String.valueOf(utilisateur.getId()))
                .issuedAt(maintenant)
                .expiresAt(expiration)
                .claim("email", utilisateur.getEmail())
                .claim(CLAIM_ROLE, utilisateur.getRole().name())
                .build();
        JwsHeader entete = JwsHeader.with(MacAlgorithm.HS256).build();
        String valeur = encodeur.encode(JwtEncoderParameters.from(entete, claims)).getTokenValue();
        return new Jeton(valeur, expiration);
    }

    public record Jeton(String valeur, Instant expiration) {
    }
}
