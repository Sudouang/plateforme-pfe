package td.insta.pfe.annee;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Objets échangés pour les années universitaires (US-13). */
public final class AnneeDtos {

    private AnneeDtos() {
    }

    public record DemandeAnnee(
            @NotBlank @Size(max = 9) String libelle,
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin) {
    }

    public record AnneeVue(Long id, String libelle, LocalDate dateDebut, LocalDate dateFin, boolean active,
            Instant archiveeLe) {

        static AnneeVue de(AnneeUniversitaire a) {
            return new AnneeVue(a.getId(), a.getLibelle(), a.getDateDebut(), a.getDateFin(), a.isActive(),
                    a.getArchiveeLe());
        }
    }

    /** Une année proposée à la lecture (US-54) ; seules les données de l'année active se modifient. */
    public record AnneeLue(Long id, String libelle, EtatAnnee etat) {

        public static AnneeLue de(AnneeUniversitaire a) {
            EtatAnnee autre = a.isArchivee() ? EtatAnnee.ARCHIVEE : EtatAnnee.NON_ACTIVE;
            return new AnneeLue(a.getId(), a.getLibelle(), a.isActive() ? EtatAnnee.ACTIVE : autre);
        }
    }

    public enum EtatAnnee {
        ACTIVE, NON_ACTIVE, ARCHIVEE
    }

    /**
     * Ce que donnerait l'archivage de cette année maintenant (US-54).
     *
     * @param conditions pourquoi l'année elle-même ne s'archive pas encore : active ou pas terminée
     * @param blocages à régler avant d'archiver
     * @param avertissements restera définitivement en l'état ; à confirmer
     * @param liste à renvoyer telle quelle pour archiver : elle change dès qu'un avertissement change
     */
    public record ControleVue(String annee, List<String> conditions, List<ConstatVue> blocages,
            List<ConstatVue> avertissements, String liste) {
    }

    public record ConstatVue(String titre, String conseil, List<String> elements) {

        static ConstatVue de(ConstatAnnee c) {
            return new ConstatVue(c.titre(), c.conseil(), c.elements().stream().map(ConstatAnnee.Element::nom).toList());
        }
    }

    /**
     * @param libelle celui de l'année, recopié par l'administrateur
     * @param liste celle du contrôle affiché
     */
    public record DemandeArchivage(@NotBlank String libelle, @NotNull String liste) {
    }
}
