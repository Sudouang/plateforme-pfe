package td.insta.pfe.avancement;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Vues de l'avancement des projets (US-31). */
public final class AvancementDtos {

    private AvancementDtos() {
    }

    /** Où en est le livrable d'un jalon pour un projet, d'après sa dernière version. */
    public enum Etat {
        /** Rien de déposé. */
        AUCUN,
        /** Dernière version déposée, pas encore relue. */
        EN_ATTENTE,
        /** L'encadrant demande des corrections sur la dernière version. */
        A_REVOIR,
        /** L'encadrant a validé la dernière version. */
        VALIDE
    }

    /**
     * Un jalon de la filière : « valides » projets sur « projets » ont leur livrable validé, soit
     * « pourcentage » (arrondi, null sans projet) ; « deposes » ont déposé au moins une version.
     */
    public record JalonAvancement(Long id, String nom, LocalDate dateLimite, boolean passe, int projets, int valides,
            int deposes, Integer pourcentage, int enRetard) {
    }

    /**
     * L'état d'un jalon pour un projet. « enRetard » : la date limite est passée sans version validée ;
     * « deposeEnRetard » : la dernière version est arrivée après la date limite.
     */
    public record EtatJalon(Long jalonId, Etat etat, Integer version, Instant deposeLe, boolean deposeEnRetard,
            boolean enRetard) {
    }

    /** Un projet et ses jalons, dans l'ordre du calendrier ; « retards » compte les jalons en retard. */
    public record ProjetAvancement(Long id, String titre, String etudiants, String encadrant, List<EtatJalon> jalons,
            int retards) {
    }

    /** Une filière : ses jalons avec leur pourcentage, puis ses projets, en retard d'abord. */
    public record AvancementFiliere(Long id, String code, String nom, List<JalonAvancement> jalons,
            List<ProjetAvancement> projets, int projetsEnRetard) {
    }

    public record Avancement(String annee, List<AvancementFiliere> filieres) {
    }
}
