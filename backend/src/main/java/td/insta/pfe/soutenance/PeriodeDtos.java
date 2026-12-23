package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** Objets échangés avec le frontend pour la période et les créneaux de soutenance (US-39). */
public final class PeriodeDtos {

    private PeriodeDtos() {
    }

    /**
     * Réglages saisis par le responsable.
     *
     * @param remplacer confirmation explicite : la filière a déjà des créneaux, à régénérer
     */
    public record DemandePeriode(
            @NotNull LocalDate dateDebut,
            @NotNull LocalDate dateFin,
            @NotNull LocalTime heureDebut,
            @NotNull LocalTime heureFin,
            @NotNull Integer dureeMinutes,
            @NotEmpty Set<DayOfWeek> jours,
            LocalTime pauseDebut,
            LocalTime pauseFin,
            boolean remplacer) {

        Reglages reglages() {
            return new Reglages(dateDebut, dateFin, heureDebut, heureFin, dureeMinutes, jours, pauseDebut, pauseFin);
        }
    }

    /** Valeurs proposées par défaut et garde-fous, pour que l'écran les reprenne du serveur. */
    public record ValeursParDefaut(LocalTime heureDebut, LocalTime heureFin, int dureeMinutes,
            List<DayOfWeek> jours, int dureeMinMinutes, int dureeMaxMinutes, int joursMax) {
    }

    public record PeriodeVue(LocalDate dateDebut, LocalDate dateFin, LocalTime heureDebut, LocalTime heureFin,
            int dureeMinutes, List<DayOfWeek> jours, LocalTime pauseDebut, LocalTime pauseFin,
            String decideur, Instant dateDecision) {

        static PeriodeVue de(PeriodeSoutenance p) {
            Reglages r = p.reglages();
            return new PeriodeVue(r.dateDebut(), r.dateFin(), r.heureDebut(), r.heureFin(), r.dureeMinutes(),
                    r.jours().stream().sorted().toList(), r.pauseDebut(), r.pauseFin(),
                    p.getAuteur().getPrenom() + " " + p.getAuteur().getNom(), p.getDateDecision());
        }
    }

    public record CreneauVue(Long id, LocalDate date, LocalTime heureDebut, LocalTime heureFin) {
        static CreneauVue de(Creneau c) {
            return new CreneauVue(c.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin());
        }
    }

    /**
     * Période d'une filière ({@code null} si elle n'est pas encore définie) et ses créneaux.
     *
     * @param soutenancesPlanifiees soutenances du planning brouillon qui utilise ces créneaux, {@code null}
     *        sans planning : il sera supprimé si la période est régénérée (US-41)
     */
    public record PeriodeFiliere(Long filiereId, String code, String nom, PeriodeVue periode,
            List<CreneauVue> creneaux, Integer soutenancesPlanifiees) {
    }

    public record Periodes(String annee, LocalDate debutAnnee, LocalDate finAnnee, ValeursParDefaut defauts,
            List<PeriodeFiliere> filieres) {
    }
}
