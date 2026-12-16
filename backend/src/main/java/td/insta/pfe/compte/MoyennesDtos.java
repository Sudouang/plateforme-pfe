package td.insta.pfe.compte;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import td.insta.pfe.compte.ImportDtos.ErreurLigne;

/** Échanges de l'API des moyennes (US-23). */
public final class MoyennesDtos {

    private MoyennesDtos() {
    }

    /** Nouvelle moyenne d'un étudiant ; null l'efface. */
    public record DemandeMoyenne(BigDecimal moyenne) {
    }

    /** Un étudiant de la filière et sa moyenne de l'année, null tant qu'elle n'est pas saisie. */
    public record MoyenneVue(Long etudiantId, String matricule, String nom, String prenom, BigDecimal moyenne,
            String saisiePar, Instant saisieLe) {
    }

    public record Moyennes(String annee, Long filiereId, String code, String nom, List<MoyenneVue> etudiants) {
    }

    /**
     * @param lignes   nombre de moyennes lues (en-tête et lignes vides exclus)
     * @param importe  vrai si les moyennes ont été enregistrées ; jamais quand il reste une erreur
     * @param moyennes lignes valides, pour l'aperçu
     * @param erreurs  lignes refusées et leurs motifs
     */
    public record RapportMoyennes(int lignes, boolean importe, List<MoyenneLue> moyennes, List<ErreurLigne> erreurs) {
    }

    /** {@code ancienne} : la moyenne que l'import remplace, null s'il n'y en avait pas. */
    public record MoyenneLue(int ligne, String matricule, String etudiant, BigDecimal moyenne, BigDecimal ancienne) {
    }
}
