package td.insta.pfe.soutenance;

/**
 * Ce qui empêche une soutenance non placée d'utiliser un créneau de la période (US-43), dans
 * l'ordre où le diagnostic le teste : chaque créneau reçoit le premier blocage rencontré.
 *
 * <p>Les quatre premiers ne dépendent que des données de la génération (disponibilités, jurés
 * autorisés, salles, soutenances déjà placées des autres filières, tenues pour fixes : H-22) ; les
 * trois suivants viennent des autres soutenances de ce brouillon ; {@link #LIBRE} signale un créneau
 * où rien ne bloque.
 */
public enum Blocage {
    ENCADRANT_INDISPONIBLE("encadrant indisponible"),
    ENCADRANT_PRIS_AILLEURS("encadrant pris dans une autre filière"),
    SALLES_PRISES_AILLEURS("salles prises par d'autres filières"),
    JURES_INSUFFISANTS("jurés autorisés disponibles insuffisants"),
    ENCADRANT_PRIS_BROUILLON("encadrant pris par une autre soutenance du brouillon"),
    SALLES_PRISES_BROUILLON("salles prises par d'autres soutenances du brouillon"),
    JURES_PRIS_BROUILLON("jurés pris par d'autres soutenances du brouillon"),
    LIBRE("encadrant, salle et jurés libres");

    private final String libelle;

    Blocage(String libelle) {
        this.libelle = libelle;
    }

    /** En toutes lettres, pour la répartition du constat. */
    public String libelle() {
        return libelle;
    }

    /** Vrai si ce blocage ne dépend pas des autres soutenances du brouillon. */
    public boolean horsBrouillon() {
        return ordinal() <= JURES_INSUFFISANTS.ordinal();
    }
}
