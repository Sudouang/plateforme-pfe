package td.insta.pfe.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import td.insta.pfe.annee.AnneeArchiveeException;

/**
 * Erreurs communes de l'API, au format RFC 9457.
 * Une contrainte d'unicité violée (deux enregistrements simultanés du même code, par
 * exemple) devient un 409 lisible au lieu d'une erreur 500. Passe avant le gestionnaire
 * standard de Spring Boot, pour que nos messages en français l'emportent.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GestionnaireErreurs {

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrite(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Cette opération entre en conflit avec des données existantes.");
    }

    /** Deux personnes ont agi en même temps sur le même enregistrement (US-16 : deux responsables). */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail modificationConcurrente(ObjectOptimisticLockingFailureException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Quelqu'un d'autre vient de traiter cet élément. Rechargez la page pour voir son état actuel.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail fichierTropGros(MaxUploadSizeExceededException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE,
                "Le fichier est trop volumineux (2 Mo au maximum).");
    }

    /**
     * Écriture sur une année archivée (US-54). Selon le moment où Hibernate écrit, le refus arrive tel
     * quel ou comme cause d'une exception de transaction : les deux donnent le même message.
     */
    @ExceptionHandler(AnneeArchiveeException.class)
    ProblemDetail anneeArchivee(AnneeArchiveeException e) {
        return e.getBody();
    }

    @ExceptionHandler(TransactionSystemException.class)
    ProblemDetail validationImpossible(TransactionSystemException e) {
        if (e.getMostSpecificCause() instanceof AnneeArchiveeException archivee) {
            return archivee.getBody();
        }
        throw e;
    }
}
