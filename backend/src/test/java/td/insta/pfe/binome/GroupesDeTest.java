package td.insta.pfe.binome;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Binôme formé directement, pour les tests des autres paquets. */
public final class GroupesDeTest {

    private GroupesDeTest() {
    }

    public static Groupe binome(AnneeUniversitaire annee, Filiere filiere, Utilisateur premier, Utilisateur second) {
        Groupe g = new Groupe(annee, filiere, premier);
        g.accueillir(second);
        return g;
    }
}
