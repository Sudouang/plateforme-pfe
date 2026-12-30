package td.insta.pfe.voeu;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import td.insta.pfe.sujet.Sujet;

/** Échanges de l'API des vœux (US-22). */
public final class VoeuxDtos {

    private VoeuxDtos() {
    }

    /**
     * Nouvelle liste, du préféré au moins désiré. La version est celle que l'étudiant a vue
     * (null s'il n'avait encore aucun vœu).
     */
    public record DemandeVoeux(Long version, @NotNull List<@NotNull Long> sujets) {
    }

    public record DemandeDateLimite(@NotNull LocalDate dateLimite) {
    }

    /** Un sujet tel qu'on le classe : de quoi le reconnaître et le retrouver dans le catalogue. */
    public record SujetVoeu(Long id, String titre, String domaine, int nbEtudiants, String encadrant,
            String entreprise) {

        static SujetVoeu de(Sujet s) {
            return new SujetVoeu(s.getId(), s.getTitre(), s.getDomaine(), s.getNbEtudiants(),
                    s.getAuteur().getPrenom() + " " + s.getAuteur().getNom(), s.getEntreprise());
        }
    }

    public record VoeuVue(int rang, SujetVoeu sujet) {
    }

    /**
     * Vœux du groupe de l'étudiant connecté. {@code ouverts} : modifiables aujourd'hui ;
     * {@code dateLimite} null tant que le responsable ne l'a pas fixée. {@code proposables} : sujets
     * validés de la filière que le groupe peut classer, selon sa taille. {@code sujetAffecte} : le
     * sujet du projet du groupe, une fois l'affectation publiée (US-24). {@code reprisDe} : année du projet
     * que le groupe reprend, sinon null ; il n'a alors aucun vœu à classer (US-80).
     * {@code dejaSoutenu} : année où l'étudiant a soutenu, s'il n'est pas réinscrit, sinon null.
     */
    public record MesVoeux(String annee, String filiere, LocalDate dateLimite, boolean ouverts, int taille,
            String camarade, Long version, List<VoeuVue> voeux, String modifiePar, Instant modifieLe,
            List<SujetVoeu> proposables, SujetVoeu sujetAffecte, String reprisDe, String dejaSoutenu) {
    }

    /** Date limite d'une filière, vue par son responsable ou l'administrateur. */
    public record CalendrierFiliere(Long filiereId, String code, String nom, LocalDate dateLimite,
            String decideur, Instant dateDecision, boolean ouverts, long groupesAvecVoeux) {
    }

    public record Calendriers(String annee, LocalDate finAnnee, List<CalendrierFiliere> filieres) {
    }
}
