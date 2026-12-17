package td.insta.pfe.reunion;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import td.insta.pfe.utilisateur.Utilisateur;

/** Comptes rendus de réunion et leurs tâches (US-30). */
public final class ReunionDtos {

    private ReunionDtos() {
    }

    /** Une tâche saisie : « id » nul pour une nouvelle, celui d'une tâche existante pour la garder. */
    public record LigneTache(Long id, String libelle, LocalDate echeance) {
    }

    /** Ce que l'encadrant saisit, à la création comme à la correction. */
    public record DemandeReunion(LocalDate date, String resume, List<LigneTache> taches) {
    }

    /** Une tâche marquée faite ou de nouveau à faire. */
    public record DemandeEtat(Boolean faite) {
    }

    /** « enRetard » : à faire et échéance passée (heure de N'Djamena). */
    public record TacheVue(Long id, String libelle, LocalDate echeance, boolean faite, String faitePar,
            Instant faiteLe, boolean enRetard) {

        static TacheVue de(TacheReunion t, LocalDate aujourdhui) {
            return new TacheVue(t.getId(), t.getLibelle(), t.getEcheance(), t.isFaite(),
                    t.getFaitePar() == null ? null : nom(t.getFaitePar()), t.getFaiteLe(), t.isEnRetard(aujourdhui));
        }
    }

    public record ReunionVue(Long id, LocalDate date, String resume, String creePar, Instant creeLe,
            Instant modifieLe, List<TacheVue> taches) {

        static ReunionVue de(Reunion r, LocalDate aujourdhui) {
            return new ReunionVue(r.getId(), r.getDateReunion(), r.getResume(), nom(r.getCreePar()), r.getCreeLe(),
                    r.getModifieLe(), r.getTaches().stream().map(t -> TacheVue.de(t, aujourdhui)).toList());
        }
    }

    /** Un projet suivi et ses réunions, la plus récente d'abord. */
    public record ProjetReunions(Long id, String titre, String filiere, String etudiants, String encadrant,
            List<ReunionVue> reunions) {
    }

    /** La page « Réunions » : bornes de l'année active pour les dates saisies. */
    public record MesReunions(String annee, LocalDate debutAnnee, LocalDate finAnnee,
            List<ProjetReunions> projets) {
    }

    /** Une tâche telle qu'annoncée par courriel. */
    public record TacheAnnoncee(String libelle, LocalDate echeance) {
    }

    /** Une réunion consignée, annoncée à un membre du groupe. */
    public record ReunionConsignee(String email, String prenom, String encadrant, String projet, LocalDate date,
            String resume, List<TacheAnnoncee> taches) {
    }

    static String nom(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }
}
