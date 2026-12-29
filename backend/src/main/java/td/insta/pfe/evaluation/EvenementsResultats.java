package td.insta.pfe.evaluation;

/** Événements de la publication des résultats (US-52). */
public final class EvenementsResultats {

    private EvenementsResultats() {
    }

    /**
     * Le résultat d'un étudiant vient d'être publié. La note n'y figure pas : aucun message ne peut
     * donc la reprendre.
     */
    public record ResultatPublie(String email, String prenom, String filiere, String projet) {
    }
}
