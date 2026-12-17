package td.insta.pfe.jalon;

import java.time.LocalDate;
import java.util.List;

/** Jalons d'une filière définis ou modifiés (US-26) : étudiants et encadrants de la filière sont prévenus. */
public final class EvenementsJalons {

    private EvenementsJalons() {
    }

    /** Ce qui a changé pour un jalon de la nouvelle liste ; null s'il est inchangé. */
    public enum Changement {
        NOUVEAU,
        MODIFIE
    }

    public record LigneCalendrier(String nom, LocalDate dateLimite, Changement changement) {
    }

    /**
     * Calendrier des jalons envoyé à un destinataire. « premiere » vaut vrai quand la filière n'avait
     * encore aucun jalon ; « supprimes » nomme les jalons retirés.
     */
    public record AvisJalons(String email, String prenom, boolean encadrant, String filiere, String annee,
            boolean premiere, List<LigneCalendrier> calendrier, List<String> supprimes) {
    }
}
