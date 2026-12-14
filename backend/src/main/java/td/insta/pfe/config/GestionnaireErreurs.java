package td.insta.pfe.config;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Erreurs communes de l'API, au format RFC 9457.
 * Une contrainte d'unicité violée (deux enregistrements simultanés du même code, par
 * exemple) devient un 409 lisible au lieu d'une erreur 500.
 */
@RestControllerAdvice
public class GestionnaireErreurs {

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrite(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Cette opération entre en conflit avec des données existantes.");
    }
}
