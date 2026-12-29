package td.insta.pfe.sujet;

/**
 * États d'un sujet (diagramme d'états du sujet). L'archivage n'en est pas un : c'est l'année qui est
 * archivée, et le sujet garde son dernier état (US-54).
 */
public enum StatutSujet {
    /** Rédigé par l'enseignant, visible de lui seul. */
    BROUILLON,
    /** En attente de la décision du responsable de filière. */
    SOUMIS,
    /** Visible dans le catalogue et ouvert aux vœux. */
    VALIDE,
    /** Refusé avec un motif ; l'enseignant peut le corriger. */
    REFUSE,
    /** Retenu par l'affectation : lié à un projet. */
    AFFECTE,
    /** Aucun groupe ne l'a obtenu à l'affectation. */
    NON_RETENU
}
