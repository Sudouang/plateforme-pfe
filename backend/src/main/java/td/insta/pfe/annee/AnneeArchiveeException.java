package td.insta.pfe.annee;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Écriture refusée, car l'année est archivée (US-54). */
public class AnneeArchiveeException extends ResponseStatusException {

    public AnneeArchiveeException(String libelle) {
        super(HttpStatus.CONFLICT, message(libelle));
    }

    static String message(String libelle) {
        return "L'année " + libelle + " est archivée : ses données ne se modifient plus.";
    }
}
