package td.insta.pfe.soutenance;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** Objets échangés avec l'écran « Planning » (US-41). */
public final class PlanningDtos {

    private PlanningDtos() {
    }

    /** @param remplacer confirmation explicite : la filière a déjà un planning brouillon */
    public record DemandePlanning(@NotNull Long filiereId, @NotNull Algorithme algorithme, boolean remplacer) {
    }

    /** Le projet tel que l'écran l'affiche : sujet, étudiants, encadrant. */
    public record ProjetVue(String sujet, List<String> etudiants, String encadrant, boolean encadrantExterne) {

        static ProjetVue de(Projet p) {
            return new ProjetVue(p.getSujet().getTitre(),
                    p.getGroupe().getMembres().stream().map(m -> nom(m.getEtudiant())).toList(),
                    nom(p.getEncadrant()), p.getEncadrant().getRole() == Role.ENCADRANT_EXTERNE);
        }
    }

    public record MembreVue(RoleJury role, String nom) {
    }

    public record SoutenanceVue(Long id, LocalDate date, LocalTime heureDebut, LocalTime heureFin, String salle,
            StatutSoutenance statut, ProjetVue projet, List<MembreVue> jury) {

        static SoutenanceVue de(Soutenance s) {
            Creneau c = s.getCreneau();
            return new SoutenanceVue(s.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin(), s.getSalle().getNom(),
                    s.getStatut(), ProjetVue.de(s.getProjet()), s.getMembres().stream()
                            .sorted(Comparator.comparing(MembreJury::getRole))
                            .map(m -> new MembreVue(m.getRole(), nom(m.getUtilisateur()))).toList());
        }
    }

    public record NonPlaceeVue(ProjetVue projet, String motif) {
    }

    public record PlanningVue(Algorithme algorithme, String decideur, Instant dateGeneration, long dureeMs,
            List<SoutenanceVue> soutenances, List<NonPlaceeVue> nonPlacees) {
    }

    /**
     * Une filière, ce qu'il faut pour générer son planning, et son planning s'il existe.
     *
     * @param creneaux nombre de créneaux de sa période (0 si elle n'est pas définie)
     * @param projets projets à soutenir, sans les projets abandonnés
     */
    public record PlanningFiliere(Long filiereId, String code, String nom, int creneaux, int projets,
            PlanningVue planning) {
    }

    public record Plannings(String annee, int sallesActives, List<PlanningFiliere> filieres) {
    }

    static String nom(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }
}
