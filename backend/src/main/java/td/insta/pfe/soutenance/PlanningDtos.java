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
     */
    public record PlanningVue(Algorithme algorithme, String decideur, Instant dateGeneration, long dureeMs,
            Qualite qualite, boolean aRegenerer, List<SoutenanceVue> soutenances, List<NonPlaceeVue> nonPlacees) {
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
