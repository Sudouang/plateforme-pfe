package td.insta.pfe.soutenance;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.validation.constraints.NotNull;
import td.insta.pfe.projet.EtatProjet;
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

    /**
     * @param horsListe n'est pas dans la liste des jurés autorisés actifs de la filière (compte
     *        désactivé compris) ; toujours faux pour l'encadrant, qui siège d'office (US-76)
     */
    public record MembreVue(RoleJury role, String nom, boolean horsListe) {
    }

    /**
     * @param creneauId le créneau, pour la grille de déplacement (US-44)
     * @param salleId la salle, pour la grille de déplacement (US-44)
     * @param deplacee déplacée à la main depuis la génération (US-44)
     * @param juryModifie jury changé à la main depuis la génération : remplacement ou échange (US-76)
     * @param placeeALaMain non placée par la génération, placée à la main depuis (US-77)
     */
    public record SoutenanceVue(Long id, LocalDate date, LocalTime heureDebut, LocalTime heureFin, String salle,
            StatutSoutenance statut, ProjetVue projet, List<MembreVue> jury, Long creneauId, Long salleId,
            boolean deplacee, boolean juryModifie, boolean placeeALaMain) {

        /** @param jures jurés autorisés actifs de la filière, en ce moment */
        static SoutenanceVue de(Soutenance s, boolean deplacee, boolean juryModifie, boolean placeeALaMain,
                Set<Long> jures) {
            Creneau c = s.getCreneau();
            return new SoutenanceVue(s.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin(), s.getSalle().getNom(),
                    s.getStatut(), ProjetVue.de(s.getProjet()), s.getMembres().stream()
                            .sorted(Comparator.comparing(MembreJury::getRole))
                            .map(m -> new MembreVue(m.getRole(), nom(m.getUtilisateur()),
                                    m.getRole() != RoleJury.ENCADRANT
                                            && !jures.contains(m.getUtilisateur().getId())))
                            .toList(),
                    c.getId(), s.getSalle().getId(), deplacee, juryModifie, placeeALaMain);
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

    /** Le dernier ajustement manuel : qui, et quand (US-44). */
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

    /**
     * Une personne qui pourrait prendre un rôle du jury (US-76), avec ce qu'en dit le serveur.
     *
     * @param jurys nombre de jurys où elle siège déjà dans ce planning, tous rôles confondus
     * @param actuel elle tient déjà ce rôle : la reposer ne fait rien
     * @param echange membre de ce jury avec ce rôle : le choisir échange les deux rôles ; {@code null}
     *        sinon
     * @param raison pourquoi elle est refusée ; pour un échange possible, un problème qu'elle a déjà
     *        et que l'échange ne corrige pas ; {@code null} sinon
     */
    public record ChoixJure(Long utilisateurId, String nom, int jurys, boolean actuel, boolean possible,
            RoleJury echange, String raison) {
    }

    /** Les personnes proposées pour un rôle du jury d'une soutenance, à la version donnée (US-76). */
    public record ChoixJury(long version, Long soutenanceId, RoleJury role, String actuel, List<ChoixJure> jures) {
    }

    /**
     * Changement d'un membre du jury (US-76) : remplacement, ou échange si la personne siège déjà
     * dans ce jury.
     *
     * @param version version du planning affiché : refusé si le planning a changé depuis
     */
    public record DemandeMembre(@NotNull Long utilisateurId, long version) {
    }

    /**
     * Les places d'une soutenance non placée (US-77) : chaque créneau de la période et chaque salle
     * active, possible ou avec la raison du refus, pour la version donnée du planning.
     */
    public record PlacesProjet(long version, Long projetId, List<PlaceCreneau> creneaux) {
    }

    /**
     * Un membre du jury proposé pour une soutenance non placée (US-77).
     *
     * @param dOffice l'encadrant interne, qui siège d'office et ne se change pas
     */
    public record MembrePropose(RoleJury role, Long utilisateurId, String nom, boolean dOffice) {
    }

    /**
     * Le jury proposé pour une place, selon la règle du glouton (US-77, H-25), et les jurés autorisés
     * actifs de la filière qui peuvent le modifier : possibles d'abord, dans l'ordre de la règle, puis
     * refusés avec leur raison.
     */
    public record PropositionJury(long version, Long projetId, Long creneauId, Long salleId,
            List<MembrePropose> membres, List<ChoixJure> jures) {
    }

    /**
     * Placement à la main d'une soutenance non placée (US-77).
     *
     * @param jury pour chaque place libre (PRESIDENT, RAPPORTEUR, et EXAMINATEUR si l'encadrant est
     *        externe), l'identifiant de la personne choisie ; l'encadrant interne siège d'office
     * @param version version du planning affiché : refusé si le planning a changé depuis
     */
    public record DemandePlacement(@NotNull Long creneauId, @NotNull Long salleId, @NotNull Map<String, Long> jury,
            long version) {
    }

    /**
     * Publication du planning (US-45, H-26).
     *
     * @param version version du planning affiché : refusé si le planning a changé depuis
     * @param nonPlaceesConfirmees les projets des soutenances non placées que l'utilisateur a vus et
     *        accepte de laisser non planifiées ; la publication est refusée s'ils ne sont pas
     *        exactement ceux du planning
     */
    public record DemandePublication(long version, @NotNull List<Long> nonPlaceesConfirmees) {
    }

    /**
     * Ce qui empêche de publier (US-45) : la soutenance concernée, ce qui ne va pas avec les données
     * du moment, et ce que l'utilisateur peut faire.
     *
     * @param soutenanceId la soutenance, pour mener à ses boutons ; {@code null} pour un projet qui
     *        n'est pas dans le planning ou une contrainte qui ne vise pas une soutenance
     * @param projet le titre du sujet ; {@code null} pour une contrainte qui ne vise pas un projet
     * @param date date de la soutenance ; {@code null} si elle n'est pas placée
     * @param heureDebut heure de la soutenance ; {@code null} si elle n'est pas placée
     * @param salle salle de la soutenance ; {@code null} si elle n'est pas placée
     */
    public record BlocagePublication(Long soutenanceId, String projet, LocalDate date, LocalTime heureDebut,
            String salle, String raison, String remede) {
    }

    /** Une soutenance non placée, à confirmer avant de publier (US-45). */
    public record NonPlaceeAPublier(Long projetId, String sujet, boolean abandonne) {
    }

    /**
     * La vérification avant publication (US-45), avec les données du moment, pour la version donnée
     * du planning.
     *
     * @param soutenances soutenances placées, qui seront planifiées
     * @param blocages ce qui empêche de publier ; vide si la publication est possible
     * @param avertissements ce qui mérite d'être lu mais n'empêche rien
     * @param nonPlacees soutenances non placées, que la publication laissera non planifiées
     */
    public record ControlesPublication(long version, int soutenances, List<BlocagePublication> blocages,
            List<String> avertissements, List<NonPlaceeAPublier> nonPlacees) {
    }

    /** Qui a publié le planning, et quand (US-45). */
    public record PublicationVue(String auteur, Instant date) {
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
     * @param projetId le projet, pour le placer à la main (US-77)
     * @param abandonne projet abandonné depuis la génération : il ne se place pas (H-25)
     */
    public record NonPlaceeVue(ProjetVue projet, String motif, CauseNonPlacement cause, Blocage blocagePrincipal,
            List<CreneauxBloques> repartition, boolean vousEtesEncadrant, Long projetId, boolean abandonne) {

        static NonPlaceeVue de(SoutenanceNonPlacee n, Long utilisateurId) {
            Repartition r = n.getRepartition();
            List<CreneauxBloques> repartition = r == null ? List.of()
                    : r.creneaux().keySet().stream()
                            .sorted(Comparator.comparingInt(r::nombre).reversed()
                                    .thenComparing(Comparator.naturalOrder()))
                            .map(b -> new CreneauxBloques(b, r.nombre(b))).toList();
            return new NonPlaceeVue(ProjetVue.de(n.getProjet()), n.getMotif(), n.getCause(),
                    r == null ? null : r.principal(), repartition,
                    n.getProjet().getEncadrant().getId().equals(utilisateurId), n.getProjet().getId(),
                    n.getProjet().getEtat() == EtatProjet.ABANDONNE);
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
     * @param ajustements nombre d'ajustements manuels depuis la génération (US-44, US-76)
     * @param deplacements parmi eux, les déplacements (US-44)
     * @param placements parmi eux, les soutenances non placées placées à la main (US-77) ; les autres
     *        changent le jury (US-76)
     * @param dernierAjustement le plus récent, ou {@code null} s'il n'y en a pas
     * @param creneaux créneaux de la période, lignes de la grille de déplacement
     * @param salles salles actives et salles encore utilisées, colonnes de la grille
     * @param horsListe membres du jury, encadrants exclus, qui ne sont pas dans la liste des jurés
     *        autorisés actifs, comptes désactivés compris (US-76)
     * @param publication auteur et date de la publication ; {@code null} pour un brouillon (US-45)
     * @param retraits publications retirées de la filière pour cette année, même avant une nouvelle
     *        génération (US-79)
     */
    public record PlanningVue(Algorithme algorithme, String decideur, Instant dateGeneration, long dureeMs,
            Qualite qualite, boolean aRegenerer, List<SoutenanceVue> soutenances, List<NonPlaceeVue> nonPlacees,
            Long id, long version, int ajustements, int deplacements, int placements,
            AjustementVue dernierAjustement, List<CreneauVue> creneaux, List<SalleVue> salles, int horsListe,
            PublicationVue publication, int retraits) {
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
