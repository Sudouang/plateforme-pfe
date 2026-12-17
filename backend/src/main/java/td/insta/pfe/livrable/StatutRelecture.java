package td.insta.pfe.livrable;

/** Où en est la relecture d'une version de livrable par l'encadrant (US-29). */
public enum StatutRelecture {
    /** Déposée, pas encore relue. */
    EN_ATTENTE("en attente de relecture"),
    /** L'encadrant demande des corrections, expliquées dans son commentaire. */
    A_REVOIR("à revoir"),
    /** L'encadrant accepte cette version. */
    VALIDE("validé");

    private final String libelle;

    StatutRelecture(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
