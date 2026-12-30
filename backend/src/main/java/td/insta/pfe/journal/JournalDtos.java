package td.insta.pfe.journal;

import java.time.Instant;
import java.util.List;

import td.insta.pfe.annee.AnneeDtos.AnneeLue;
import td.insta.pfe.utilisateur.Role;

/** Réponses de la lecture du journal (US-55). */
public final class JournalDtos {

    private JournalDtos() {
    }

    /**
     * @param annee celle dont le journal est lu ; {@code null} si aucune n'est choisie ni active
     * @param annees celles que l'on peut choisir, la plus récente d'abord
     * @param ouvertLe le début du journal : les actions plus anciennes n'y sont pas
     * @param total nombre de lignes de l'année pour ce type d'action, toutes pages comprises
     */
    public record PageJournal(AnneeLue annee, List<AnneeLue> annees, Instant ouvertLe, List<LigneVue> lignes,
            long total, int page, int taille) {
    }

    /** @param role celui de l'auteur au moment de l'action */
    public record LigneVue(Long id, Instant date, ActionJournal action, String auteur, Role role, String filieres,
            String objet, String detail) {

        static LigneVue de(LigneJournal l) {
            return new LigneVue(l.getId(), l.getDate(), l.getAction(),
                    l.getAuteur().getPrenom() + " " + l.getAuteur().getNom(), l.getRoleAuteur(), l.getFilieres(),
                    l.getObjet(), l.getDetail());
        }
    }
}
