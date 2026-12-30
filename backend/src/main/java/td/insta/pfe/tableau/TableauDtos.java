package td.insta.pfe.tableau;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import td.insta.pfe.livrable.StatutRelecture;
import td.insta.pfe.reunion.ReunionDtos.TacheVue;
import td.insta.pfe.utilisateur.Role;

/** Les tableaux de bord de l'étudiant (US-34), de l'encadrant (US-35) et de l'administrateur (US-37). */
public final class TableauDtos {

    private TableauDtos() {
    }

    /** Où en est le livrable d'un jalon, d'après sa dernière version. */
    public enum Etat {
        AUCUN,
        EN_ATTENTE,
        A_REVOIR,
        VALIDE
    }

    /** Le projet de l'étudiant, une fois l'affectation publiée. */
    public record ProjetResume(Long id, String titre, String encadrant, String entreprise, String etudiants) {
    }

    /**
     * Avant l'affectation : binôme (camarade, invitation envoyée, invitations reçues) et vœux
     * (nombre classé, date limite, campagne ouverte).
     */
    public record Etapes(boolean binomesAutorises, boolean binomeComplet, String camarade, String invitationEnvoyee,
            int invitationsRecues, int voeux, LocalDate dateLimiteVoeux, boolean voeuxOuverts) {
    }

    /** Un jalon : jours restants (négatifs s'il est passé) et état de son livrable. */
    public record Echeance(Long jalonId, String nom, LocalDate dateLimite, long jours, Etat etat, Integer version) {
    }

    /** La relecture d'une version par l'encadrant. */
    public record Relecture(String jalon, int version, StatutRelecture statut, String commentaire, String reluPar,
            Instant reluLe) {
    }

    /** La dernière réunion consignée et ses tâches encore à faire. */
    public record DerniereReunion(Long id, LocalDate date, String resume, String encadrant, int taches,
            List<TacheVue> aFaire) {
    }

    /**
     * {@code projet} null avant l'affectation, et {@code etapes} null après. {@code prochaine} :
     * le prochain jalon (date limite aujourd'hui ou plus tard) ; {@code retards} : jalons passés
     * sans version validée. {@code resultatPublie} : le résultat de sa soutenance est publié (US-53) ; la
     * note n'est jamais ici. {@code dejaSoutenu} : année où il a soutenu, s'il n'est pas réinscrit cette année ;
     * tout le reste est alors vide (US-80).
     */
    public record TableauEtudiant(String annee, String filiere, ProjetResume projet, Etapes etapes,
            Echeance prochaine, List<Echeance> retards, List<Relecture> relectures, DerniereReunion reunion,
            boolean resultatPublie, String dejaSoutenu) {
    }

    /**
     * Un projet que l'encadrant suit : jalons validés sur le calendrier de sa filière, jalons en
     * retard (date limite passée, dernière version non validée), dernière réunion, tâches en retard
     * sur toutes ses réunions et versions qui attendent une relecture.
     */
    public record ProjetEncadre(Long id, String titre, String filiere, String etudiants, int valides, int jalons,
            List<String> retards, LocalDate derniereReunion, int tachesEnRetard, int aRelire) {
    }

    /** Une dernière version en attente de relecture ; « jours » : depuis son dépôt. */
    public record ARelire(Long livrableId, Long projetId, String projet, String etudiants, String jalon,
            int version, Instant deposeLe, long jours, boolean enRetard) {
    }

    /** Projets en retard d'abord ; versions à relire de la plus ancienne à la plus récente. */
    public record TableauEncadrant(String annee, List<ProjetEncadre> projets, List<ARelire> aRelire) {
    }

    /**
     * Comptes d'un rôle (US-37) : « actifs » et « desactives » ; parmi les actifs, ceux
     * « connectesRecemment » (dans les {@link TableauAdministrateur#joursConnexion} derniers jours) et
     * ceux « jamaisConnectes ».
     */
    public record ComptesRole(Role role, int actifs, int desactives, int connectesRecemment, int jamaisConnectes) {
    }

    /**
     * Étudiants actifs d'une filière, avec les mêmes mesures de connexion que par rôle. {@code dejaSoutenu} :
     * ceux d'entre eux qui ont soutenu une année passée et ne sont pas réinscrits (US-80).
     */
    public record ComptesFiliere(Long id, String code, String nom, boolean active, int etudiants,
            int dejaSoutenu, int connectesRecemment, int jamaisConnectes) {
    }

    /** Un département : ses enseignants et responsables actifs, puis ses filières. */
    public record ComptesDepartement(Long id, String code, String nom, boolean actif, int enseignants,
            int responsables, List<ComptesFiliere> filieres) {
    }

    /** Ce qui s'est passé sur la plateforme pendant les {@link TableauAdministrateur#joursActivite} derniers jours. */
    public record Activite(int sujetsSoumis, int livrablesDeposes, int relectures, int reunions,
            int nouveauxComptes) {
    }

    /**
     * Tableau de bord d'utilisation de l'administrateur (US-37). Les départements et filières
     * désactivés n'apparaissent que s'ils comptent encore des comptes actifs.
     */
    public record TableauAdministrateur(int comptesActifs, int joursConnexion, List<ComptesRole> roles,
            List<ComptesDepartement> departements, int joursActivite, Activite activite) {
    }
}
