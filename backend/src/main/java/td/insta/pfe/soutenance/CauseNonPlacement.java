package td.insta.pfe.soutenance;

/**
 * Cause principale d'une soutenance non placée (US-43, cahier des charges 6.5).
 *
 * <p>Les quatre premières sont démontrées avec les données de la génération (H-22) : aucun créneau
 * de la période ne convient, même si l'on considère la soutenance seule ; la cause est alors le
 * blocage le plus fréquent. Les deux dernières ne le sont pas : la soutenance serait possible seule,
 * et le constat ne dit pas si un autre planning pourrait la placer.
 */
public enum CauseNonPlacement {
    ENCADRANT_INDISPONIBLE,
    ENCADRANT_PRIS_AILLEURS,
    SALLES_PRISES_AILLEURS,
    JURES_INSUFFISANTS,
    /** Possible seule, mais ses créneaux possibles sont pris par d'autres soutenances du brouillon. */
    CONCURRENCE,
    /** Un créneau semble encore libre dans le brouillon : le calcul s'est arrêté sans l'utiliser. */
    PLACE_ENCORE_LIBRE;

    public boolean demontree() {
        return this != CONCURRENCE && this != PLACE_ENCORE_LIBRE;
    }

    /** La cause démontrée qui correspond à un blocage hors brouillon. */
    static CauseNonPlacement de(Blocage blocage) {
        return switch (blocage) {
            case ENCADRANT_INDISPONIBLE -> ENCADRANT_INDISPONIBLE;
            case ENCADRANT_PRIS_AILLEURS -> ENCADRANT_PRIS_AILLEURS;
            case SALLES_PRISES_AILLEURS -> SALLES_PRISES_AILLEURS;
            case JURES_INSUFFISANTS -> JURES_INSUFFISANTS;
            default -> throw new IllegalArgumentException("Blocage du brouillon : " + blocage);
        };
    }
}
