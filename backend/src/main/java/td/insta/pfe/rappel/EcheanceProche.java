package td.insta.pfe.rappel;

import java.time.LocalDate;

/**
 * Rappel à un étudiant dont le projet n'a encore rien déposé pour un jalon proche (US-33) ;
 * « jours » compte les jours restants jusqu'à la date limite (1 à 3).
 */
public record EcheanceProche(String email, String prenom, String projet, String jalon, LocalDate dateLimite,
        long jours) {
}
