package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.List;

/** Requêtes et réponses du retrait de la publication (US-79). */
public final class RetraitDtos {

    private RetraitDtos() {
    }

    /**
     * @param version version du planning affiché
     * @param motif motif interne, de 10 à 500 caractères, lu seulement par le responsable de la
     *        filière et l'administrateur
     */
    public record DemandeRetrait(long version, String motif) {
    }

    /**
     * Ce que ferait le retrait maintenant.
     *
     * @param refus raison pour laquelle le retrait est impossible, ou {@code null}
     * @param aPrevenir personnes actives notifiées d'une convocation de cette publication, hors
     *        étudiants d'une soutenance non placée : chacune recevra un avis
     * @param nonPrevenus noms des personnes au compte désactivé depuis, qui ne recevront rien
     * @param convocationsEnvoyees les convocations de cette publication ont été envoyées
     * @param premiereSoutenance début de la première soutenance placée : le retrait est refusé dès cet instant
     */
    public record ApercuRetrait(long version, String refus, int aPrevenir, List<String> nonPrevenus,
            boolean convocationsEnvoyees, Instant premiereSoutenance) {
    }

    /**
     * L'avis de retrait d'une publication, avec l'état de ses messages.
     *
     * @param sansReprise pourquoi la reprise n'est plus proposée (nouvelle publication), ou {@code null}
     */
    public record AvisVue(boolean enCours, boolean interrompu, int acceptees, int echecs, int aEnvoyer,
            int nonPrevenus, List<String> nomsNonPrevenus, boolean reprisePossible, String sansReprise) {
    }

    /**
     * Un retrait de publication.
     *
     * @param avis {@code null} si personne n'avait été notifié d'une convocation
     */
    public record RetraitVue(Long id, String publiePar, Instant publieLe, String retirePar, Instant retireLe,
            String motif, AvisVue avis) {
    }

    /** Les retraits d'une filière pour l'année active, du plus récent au plus ancien. */
    public record Retraits(Long filiereId, List<RetraitVue> retraits) {
    }
}
