package td.insta.pfe.stockage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** Stockage des tests : en mémoire, à la place du S3 absent de l'intégration continue. */
@Component
@Primary
public class StockageMemoire implements Stockage {

    private final Map<String, byte[]> fichiers = new ConcurrentHashMap<>();

    @Override
    public void ranger(String cle, byte[] contenu, String typeMime) {
        fichiers.put(cle, contenu.clone());
    }

    @Override
    public byte[] lire(String cle) {
        return fichiers.get(cle).clone();
    }

    @Override
    public void supprimer(String cle) {
        fichiers.remove(cle);
    }

    public boolean contient(String cle) {
        return fichiers.containsKey(cle);
    }
}
