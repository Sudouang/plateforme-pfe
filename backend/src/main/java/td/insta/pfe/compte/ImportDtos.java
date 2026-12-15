package td.insta.pfe.compte;

import java.util.List;

/** Rapport d'import d'étudiants (US-12). */
public final class ImportDtos {

    private ImportDtos() {
    }

    /**
     * @param lignes    nombre d'étudiants lus (en-tête et lignes vides exclus)
     * @param importe   vrai si les comptes ont été créés ; jamais quand il reste une erreur
     * @param etudiants lignes valides, pour l'aperçu
     * @param erreurs   lignes refusées et leurs motifs
     */
    public record RapportImport(int lignes, boolean importe, List<EtudiantLu> etudiants,
            List<ErreurLigne> erreurs) {
    }

    public record EtudiantLu(int ligne, String nom, String prenom, String email, String matricule,
            Long filiereId, String filiereCode, String filiereNom) {
    }

    /** {@code identite} aide à retrouver la ligne : « Prénom Nom », ou l'e-mail. */
    public record ErreurLigne(int ligne, String identite, List<String> messages) {
    }
}
