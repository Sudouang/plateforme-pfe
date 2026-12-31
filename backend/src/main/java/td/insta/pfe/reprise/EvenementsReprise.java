package td.insta.pfe.reprise;

/** Avis envoyés quand un projet non soutenu est repris, ou quand sa reprise est annulée (US-80). */
public final class EvenementsReprise {

    private EvenementsReprise() {
    }

    /**
     * Pour un étudiant du groupe ou pour l'encadrant. {@code etudiants} : pour l'encadrant, ceux qui
     * reprennent le projet ; pour un étudiant, l'autre membre du binôme, ou null. {@code anterieur} : le projet
     * a commencé avant la plateforme.
     */
    public record AvisReprise(String email, String prenom, boolean encadrant, boolean annulee, String filiere,
            String titre, String annee, String anneeOrigine, String nomEncadrant, String etudiants,
            boolean anterieur) {
    }

    /** Pour un étudiant qui a déjà soutenu et revient dans les listes de l'année, ou en sort de nouveau. */
    public record AvisReinscription(String email, String prenom, boolean annulee, String filiere, String annee) {
    }
}
