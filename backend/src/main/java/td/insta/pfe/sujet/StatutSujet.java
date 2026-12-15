package td.insta.pfe.sujet;

/** États d'un sujet (diagramme d'états du sujet). */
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
    NON_RETENU,
    /** Année archivée : consultable dans l'historique. */
    ARCHIVE
}
