package td.insta.pfe.evaluation;

import java.util.List;

/** Publication des résultats d'une filière (US-52). */
public final class PublicationResultatsDtos {

    private PublicationResultatsDtos() {
    }

    /** Pourquoi une soutenance ne sera pas publiée. */
    public enum Raison {
        NON_VALIDEE, NOTE_MANQUANTE, NON_PLACEE
    }

    public record ProjetVu(String projet, List<String> etudiants) {
    }

    /** @param notesSaisies avec {@code notesAttendues}, l'avancement ; zéro pour un projet non placé */
    public record ProjetNonPublie(String projet, List<String> etudiants, Raison raison, int notesSaisies,
            int notesAttendues) {
    }

    /**
     * Ce que ferait la publication maintenant.
     *
     * @param liste à renvoyer telle quelle pour publier : elle change dès qu'une ligne ci-dessous change
     * @param dejaPublies nombre de résultats publiés avant
     * @param aPrevenir nombre d'étudiants qui recevront une notification et un e-mail
     * @param nonPrevenus noms des étudiants au compte désactivé, qui ne recevront rien
     */
    public record ApercuPublication(String liste, List<ProjetVu> aPublier, List<ProjetNonPublie> nonPublies,
            int dejaPublies, int aPrevenir, List<String> nonPrevenus) {
    }

    /** @param liste celle de l'aperçu affiché */
    public record DemandePublication(String liste) {
    }

    public record PublicationFaite(int publies, int prevenus, List<String> nonPrevenus) {
    }
}
