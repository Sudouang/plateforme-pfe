package td.insta.pfe.soutenance;

/** État du message d'une personne (US-78). « Acceptée » ne veut pas dire « reçue ». */
public enum StatutConvocation {
    A_ENVOYER,
    /** Accepté par le serveur de messagerie. */
    ACCEPTEE,
    ECHEC,
    /** Compte désactivé : pas de message ; la reprise le convoque s'il a été réactivé. */
    NON_CONVOQUE
}
