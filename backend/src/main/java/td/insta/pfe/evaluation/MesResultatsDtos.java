package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Le résultat publié que lit l'étudiant (US-53, H-43). Ni les notes d'un juré, ni son nom, ni la date ou
 * l'auteur de la validation n'y figurent.
 */
public final class MesResultatsDtos {

    private MesResultatsDtos() {
    }

    /**
     * @param soutenanceId relie le résultat à sa soutenance dans « Mes soutenances »
     * @param noteFinale sur 20, celle enregistrée à la validation, jamais recalculée
     * @param criteres dans l'ordre de la grille
     */
    public record MonResultat(Long soutenanceId, BigDecimal noteFinale, Instant publieLe,
            List<MoyenneCritere> criteres) {
    }

    /**
     * @param ponderation en pourcentage
     * @param moyenne celle du jury, sur 20, arrondie au centième pour l'affichage
     */
    public record MoyenneCritere(String libelle, int ponderation, BigDecimal moyenne) {
    }
}
