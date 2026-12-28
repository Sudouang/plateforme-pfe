package td.insta.pfe.soutenance;

import java.time.Instant;
import java.util.List;

/** Requêtes et réponses de l'envoi des convocations (US-78). */
public final class ConvocationsDtos {

    private ConvocationsDtos() {
    }

    /** @param version version du planning affiché */
    public record DemandeConvocations(long version) {
    }

    /**
     * Qui serait convoqué maintenant, en nombre de personnes.
     *
     * @param nonConvoques noms des personnes au compte désactivé, qui ne recevront rien
     */
    public record Apercu(int jures, int etudiants, int externes, int avis, List<String> nonConvoques) {
    }

    /**
     * L'envoi fait pour la publication en cours.
     *
     * @param enCours le serveur envoie encore des messages
     * @param interrompu des messages restent à envoyer alors que plus rien ne tourne (redémarrage)
     * @param acceptees messages acceptés par le serveur de messagerie, ce qui ne prouve pas la réception
     */
    public record EnvoiVue(String auteur, Instant date, boolean enCours, boolean interrompu, int acceptees,
            int echecs, int aEnvoyer, int nonConvoques, List<String> nomsNonConvoques) {
    }

    /** @param envoi {@code null} tant que les convocations n'ont pas été envoyées */
    public record EtatConvocations(long planningId, long version, Apercu apercu, EnvoiVue envoi) {
    }
}
