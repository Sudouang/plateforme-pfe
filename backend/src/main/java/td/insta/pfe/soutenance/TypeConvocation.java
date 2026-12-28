package td.insta.pfe.soutenance;

/** Ce que reçoit une personne lors de l'envoi des convocations (US-78, H-27). */
public enum TypeConvocation {
    /** Membre du jury d'au moins une soutenance. */
    JURE,
    /** Étudiant d'une soutenance planifiée. */
    ETUDIANT,
    /** Encadrant externe invité à la soutenance de son projet (H-17) : il ne siège pas au jury. */
    EXTERNE,
    /** Étudiant d'une soutenance non placée : avis qu'elle n'est pas encore planifiée. */
    AVIS
}
