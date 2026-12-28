package td.insta.pfe.commun.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

import org.openpdf.text.Image;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Le logo de l'INSTA des documents à afficher (US-46) : une copie réduite (400 × 400 px) du logo
 * transparent fourni par l'INSTA. S'il manque ou ne se lit pas, le document est produit sans logo.
 */
@Component
public class LogoInsta {

    static final String CHEMIN_PAR_DEFAUT = "pdf/logo-insta.png";
    private static final Logger LOG = LoggerFactory.getLogger(LogoInsta.class);

    private final String chemin;

    @Autowired
    public LogoInsta() {
        this(CHEMIN_PAR_DEFAUT);
    }

    /** Pour les tests : un logo lu ailleurs dans le classpath. */
    public LogoInsta(String chemin) {
        this.chemin = chemin;
    }

    /** Une nouvelle image à chaque document, ou rien si le logo ne se lit pas. */
    public Optional<Image> image() {
        try (InputStream flux = LogoInsta.class.getClassLoader().getResourceAsStream(chemin)) {
            if (flux == null) {
                LOG.warn("Logo de l'INSTA introuvable ({}) : le PDF est produit sans logo.", chemin);
                return Optional.empty();
            }
            return Optional.of(Image.getInstance(flux.readAllBytes()));
        } catch (IOException | RuntimeException e) {
            LOG.warn("Logo de l'INSTA illisible ({}) : le PDF est produit sans logo.", chemin, e);
            return Optional.empty();
        }
    }
}
