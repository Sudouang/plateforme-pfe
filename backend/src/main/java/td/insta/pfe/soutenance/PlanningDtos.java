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

    /**
     * @param creneauId le créneau, pour la grille de déplacement (US-44)
     * @param salleId la salle, pour la grille de déplacement (US-44)
     * @param deplacee déplacée à la main depuis la génération (US-44)
     */
    public record SoutenanceVue(Long id, LocalDate date, LocalTime heureDebut, LocalTime heureFin, String salle,
            StatutSoutenance statut, ProjetVue projet, List<MembreVue> jury, Long creneauId, Long salleId,
            boolean deplacee) {

        static SoutenanceVue de(Soutenance s, boolean deplacee) {
            Creneau c = s.getCreneau();
            return new SoutenanceVue(s.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin(), s.getSalle().getNom(),
                    s.getStatut(), ProjetVue.de(s.getProjet()), s.getMembres().stream()
                            .sorted(Comparator.comparing(MembreJury::getRole))
                            .map(m -> new MembreVue(m.getRole(), nom(m.getUtilisateur()))).toList(),
                    c.getId(), s.getSalle().getId(), deplacee);
        }
    }

    /** Une ligne de la grille de déplacement : un créneau de la période (US-44). */
    public record CreneauVue(Long id, LocalDate date, LocalTime heureDebut, LocalTime heureFin) {

        static CreneauVue de(Creneau c) {
            return new CreneauVue(c.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin());
        }
    }

    /** Une colonne de la grille de déplacement : une salle active, ou une salle encore utilisée (US-44). */
    public record SalleVue(Long id, String nom) {
    }

    /** Le dernier déplacement manuel : qui, et quand (US-44). */
    public record AjustementVue(String auteur, Instant date) {
    }

    /**
     * Déplacement d'une soutenance (US-44).
     *
     * @param version version du planning affiché : refusé si le planning a changé depuis
     */
    public record DemandeDeplacement(@NotNull Long creneauId, @NotNull Long salleId, long version) {
    }

    /**
     * État d'une case de la grille pour la soutenance à déplacer (US-44), calculé par le serveur avec
     * les mêmes règles que le déplacement lui-même.
     *
     * @param actuelle la place actuelle de la soutenance : la reposer ne fait rien
     * @param raison pourquoi la case est refusée ; {@code null} si elle est possible
     */
    public record PlaceSalle(Long salleId, String nom, boolean possible, boolean actuelle, String raison) {
    }

    /** Un créneau et ses salles (US-44). */
    public record PlaceCreneau(Long creneauId, LocalDate date, LocalTime heureDebut, LocalTime heureFin,
            List<PlaceSalle> salles) {
    }

    /** Toutes les places possibles ou non d'une soutenance, pour la version donnée du planning (US-44). */
    public record Places(long version, Long soutenanceId, List<PlaceCreneau> creneaux) {
    }

    /** Nombre de créneaux de la période arrêtés par un blocage (US-43). */
    public record CreneauxBloques(Blocage blocage, int creneaux) {
    }

    /**
     * Une soutenance non placée et son constat (US-43).
     *
     * @param motif le constat en toutes lettres : ce qui bloque, qui est concerné, et la répartition
     * @param cause cause principale ; {@code null} pour un planning généré avant l'US-43
     * @param blocagePrincipal blocage le plus fréquent, hors créneaux libres : c'est sur lui que se
     *        fonde « que faire » ; {@code null} avant l'US-43 ou si tous les créneaux sont libres
     * @param repartition créneaux de la période par blocage, du plus fréquent au moins fréquent ; leur
     *        somme est le nombre de créneaux de la période
     * @param vousEtesEncadrant l'appelant encadre ce projet : il peut saisir lui-même ses disponibilités
     */
    public record NonPlaceeVue(ProjetVue projet, String motif, CauseNonPlacement cause, Blocage blocagePrincipal,
            List<CreneauxBloques> repartition, boolean vousEtesEncadrant) {

        static NonPlaceeVue de(SoutenanceNonPlacee n, Long utilisateurId) {
            Repartition r = n.getRepartition();
            List<CreneauxBloques> repartition = r == null ? List.of()
                    : r.creneaux().keySet().stream()
                            .sorted(Comparator.comparingInt(r::nombre).reversed()
                                    .thenComparing(Comparator.naturalOrder()))
                            .map(b -> new CreneauxBloques(b, r.nombre(b))).toList();
            return new NonPlaceeVue(ProjetVue.de(n.getProjet()), n.getMotif(), n.getCause(),
                    r == null ? null : r.principal(), repartition,
                    n.getProjet().getEncadrant().getId().equals(utilisateurId));
        }
    }

    /**
     * Contraintes souples du planning (US-42), avant pondération, et leur total pondéré (H-20) : plus
     * il est bas, mieux c'est. Absent pour un planning généré avant l'US-42.
     */
    public record Qualite(long equilibre, long trous, long specialite, long salles, long total) {
    }

    /**
     * @param dureeMs durée de toute la génération : lecture, calcul et enregistrement
     * @param aRegenerer la liste des jurés autorisés a changé depuis la génération (US-75)
     * @param id identifiant du planning, pour le déplacer (US-44)
     * @param version version à renvoyer avec un déplacement (US-44)
     * @param ajustements nombre de déplacements manuels depuis la génération (US-44)
     * @param dernierAjustement le plus récent, ou {@code null} s'il n'y en a pas
     * @param creneaux créneaux de la période, lignes de la grille de déplacement
     * @param salles salles actives et salles encore utilisées, colonnes de la grille
     */
    public record PlanningVue(Algorithme algorithme, String decideur, Instant dateGeneration, long dureeMs,
            Qualite qualite, boolean aRegenerer, List<SoutenanceVue> soutenances, List<NonPlaceeVue> nonPlacees,
            Long id, long version, int ajustements, AjustementVue dernierAjustement, List<CreneauVue> creneaux,
            List<SalleVue> salles) {
    }

    /**
     * Une filière, ce qu'il faut pour générer son planning, et son planning s'il existe.
     *
     * @param creneaux nombre de créneaux de sa période (0 si elle n'est pas définie)
     * @param projets projets à soutenir, sans les projets abandonnés
     * @param juresAutorises nombre de jurés de la liste enregistrée, actifs ou non ; {@code null} tant
     *        qu'elle n'est pas enregistrée et que la génération est refusée (US-75)
     */
    public record PlanningFiliere(Long filiereId, String code, String nom, int creneaux, int projets,
            Integer juresAutorises, PlanningVue planning) {
    }

    /**
     * @param calculEnCours un calcul de planning est en cours, pour cette filière ou une autre (US-42)
     * @param filiereEnCalcul code de la filière en cours de calcul, si elle fait partie du périmètre
     *        de l'appelant ; {@code null} sinon
     */
    public record Plannings(String annee, int sallesActives, List<PlanningFiliere> filieres, boolean calculEnCours,
            String filiereEnCalcul) {
    }

    static String nom(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }
}
