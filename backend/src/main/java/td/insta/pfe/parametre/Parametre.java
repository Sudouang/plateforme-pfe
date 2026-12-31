package td.insta.pfe.parametre;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;

/** Un réglage de la plateforme, créé par une migration : sa clé et sa valeur en texte. */
@Entity
@HorsAnnee
@Table(name = "parametre")
public class Parametre {

    @Id
    @Column(length = 100)
    private String cle;

    @Column(nullable = false, length = 500)
    private String valeur;

    protected Parametre() {
        // requis par JPA
    }

    public String getCle() {
        return cle;
    }

    public String getValeur() {
        return valeur;
    }

    public void setValeur(String valeur) {
        this.valeur = valeur;
    }
}
