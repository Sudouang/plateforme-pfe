package td.insta.pfe.commun;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Motif interne obligatoire d'une décision annulée : retrait d'une publication (US-79, H-28) ou
 * annulation d'une validation de notes (US-52). Seuls le responsable de la filière et l'administrateur
 * le lisent ; aucun e-mail, aucune notification ni aucun journal ne le reprend.
 */
public final class MotifInterne {

    private static final int MIN = 10;
    private static final int MAX = 500;

    private MotifInterne() {
    }

    /** Le motif sans espaces autour, ou un refus ; {@code decision} complète « Le motif … ». */
    public static String verifier(String motif, String decision) {
        String texte = motif == null ? "" : motif.strip();
        if (texte.length() < MIN || texte.length() > MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif " + decision + " doit compter de "
                    + MIN + " à " + MAX + " caractères (il en compte " + texte.length() + ").");
        }
        return texte;
    }
}
