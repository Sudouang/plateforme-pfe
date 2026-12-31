package td.insta.pfe.journal;

/** Les actions sensibles que garde le journal (US-55, BNF-10) : validation, affectation et notes. */
public enum ActionJournal {
    SUJET_VALIDE,
    SUJET_REFUSE,
    /** L'administrateur a changé le seuil des sujets à comparer (US-57). */
    SEUIL_SUJETS_MODIFIE,
    AFFECTATION_LANCEE,
    AFFECTATION_RELANCEE,
    /** Les vœux ont rouvert : l'affectation lancée est effacée. */
    AFFECTATION_ANNULEE,
    AFFECTATION_AJUSTEE,
    AFFECTATION_PUBLIEE,
    /** Un membre du jury a saisi, modifié ou effacé des notes. */
    NOTES_MODIFIEES,
    NOTES_VALIDEES,
    VALIDATION_ANNULEE,
    RESULTATS_PUBLIES,
    MOYENNE_SAISIE,
    MOYENNE_MODIFIEE,
    MOYENNE_EFFACEE,
    MOYENNES_IMPORTEES,
    /** Un projet non soutenu continue dans l'année active (US-80). */
    PROJET_REPRIS,
    REPRISE_ANNULEE,
    /** Un projet commencé avant la plateforme continue dans l'année active (US-80). */
    PROJET_ANTERIEUR_AJOUTE,
    /** Un étudiant qui a déjà soutenu revient dans les listes de l'année (US-80). */
    ETUDIANT_REINSCRIT,
    REINSCRIPTION_ANNULEE
}
