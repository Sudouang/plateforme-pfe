package td.insta.pfe.modele;

import java.nio.file.Path;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * Le modèle de langue de l'application (US-56), ouvert après le démarrage pour ne pas le retarder. Sans dossier
 * configuré, ou si le modèle est illisible, l'application marche normalement : {@link #pret()} est vide.
 */
@Component
public class ModeleLocal {

    private static final Logger LOG = LoggerFactory.getLogger(ModeleLocal.class);

    private final String dossier;
    private final int longueurMax;
    private volatile ModeleLangue modele;

    ModeleLocal(@Value("${app.modele.dossier:}") String dossier,
            @Value("${app.modele.longueur-max:128}") int longueurMax) {
        this.dossier = dossier;
        this.longueurMax = longueurMax;
    }

    public Optional<ModeleLangue> pret() {
        return Optional.ofNullable(modele);
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void ouvrir() {
        if (dossier.isBlank()) {
            return;
        }
        long debut = System.nanoTime();
        try {
            ModeleLangue ouvert = ModeleLangue.ouvrir(Path.of(dossier), longueurMax);
            ouvert.lire("Un premier texte, pour préparer le calcul.");
            modele = ouvert;
            LOG.info("Modèle de langue prêt en {} ms.", (System.nanoTime() - debut) / 1_000_000);
        } catch (Exception | LinkageError e) {
            // Une bibliothèque native absente lève une LinkageError : elle ne doit rien bloquer non plus.
            LOG.warn("Modèle de langue indisponible : l'application continue sans lui.", e);
        }
    }

    @PreDestroy
    void fermer() {
        if (modele != null) {
            modele.close();
        }
    }
}
