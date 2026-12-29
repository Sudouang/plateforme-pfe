package td.insta.pfe.annee;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Action réservée à l'année active, demandée sur une autre année (US-54). */
public class AnneeNonActiveException extends ResponseStatusException {

    public AnneeNonActiveException(String libelle) {
        super(HttpStatus.CONFLICT, message(libelle));
    }

    /** Le même texte sert au refus et à la fiche qui explique l'absence des boutons. */
    static String message(String libelle) {
        return "L'année " + libelle + " n'est pas active : ses sujets et ses plannings ne se modifient pas. "
                + "Si c'est nécessaire, demandez à l'administrateur de la rendre active.";
    }
}
