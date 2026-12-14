package td.insta.pfe.utilisateur;

/** Rôles de la plateforme (diagramme de classes, énumération Role). */
public enum Role {
    ETUDIANT,
    ENSEIGNANT,
    /** Responsable de filière ou chef de département : valide les sujets, planifie. */
    RESPONSABLE,
    ADMINISTRATEUR,
    ENCADRANT_EXTERNE
}
