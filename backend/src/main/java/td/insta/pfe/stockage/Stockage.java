package td.insta.pfe.stockage;

/** Fichiers déposés sur la plateforme (livrables, US-27), rangés sous une clé unique. */
public interface Stockage {

    void ranger(String cle, byte[] contenu, String typeMime);

    byte[] lire(String cle);

    void supprimer(String cle);
}
