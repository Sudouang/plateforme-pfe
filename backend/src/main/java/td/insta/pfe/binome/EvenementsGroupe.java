package td.insta.pfe.binome;

/**
 * Événements publiés pendant la transaction qui modifie un groupe, pour que les données qui en
 * dépendent (les vœux, US-22) suivent sans que le binôme les connaisse.
 */
public final class EvenementsGroupe {

    private EvenementsGroupe() {
    }

    /** Le groupe d'un étudiant seul va être supprimé : il rejoint un binôme. */
    public record GroupeVaDisparaitre(Long groupeId) {
    }

    /** Un second étudiant vient de rejoindre le groupe. */
    public record BinomeForme(Long groupeId) {
    }
}
