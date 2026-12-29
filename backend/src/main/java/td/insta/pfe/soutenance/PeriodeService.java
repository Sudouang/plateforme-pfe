package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.soutenance.PeriodeDtos.CreneauVue;
import td.insta.pfe.soutenance.PeriodeDtos.DemandePeriode;
import td.insta.pfe.soutenance.PeriodeDtos.PeriodeFiliere;
import td.insta.pfe.soutenance.PeriodeDtos.PeriodeVue;
import td.insta.pfe.soutenance.PeriodeDtos.Periodes;
import td.insta.pfe.soutenance.PeriodeDtos.ValeursParDefaut;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Période des soutenances de chaque filière pour l'année active et génération de ses créneaux
 * (US-39, BF-16), par le responsable de la filière ou l'administrateur.
 *
 * <p>Valeurs par défaut du cahier des charges, modifiables à chaque période et à confirmer par
 * l'INSTA (backlog, H-05 à H-11) : 45 min, de 8 h à 17 h, du lundi au vendredi, sans pause.
 * Les limites de durée et de longueur sont des garde-fous contre une faute de frappe, pas des
 * règles de l'INSTA.
 */
@Service
@Transactional
public class PeriodeService {

    static final LocalTime HEURE_DEBUT_DEFAUT = LocalTime.of(8, 0);
    static final LocalTime HEURE_FIN_DEFAUT = LocalTime.of(17, 0);
    static final int DUREE_DEFAUT = 45;
    static final List<DayOfWeek> JOURS_DEFAUT = List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

    /** Garde-fous : au plus 31 jours, des soutenances de 15 min à 4 h. */
    static final int JOURS_MAX = 31;
    static final int DUREE_MIN = 15;
    static final int DUREE_MAX = 240;

    private static final ValeursParDefaut DEFAUTS = new ValeursParDefaut(HEURE_DEBUT_DEFAUT, HEURE_FIN_DEFAUT,
            DUREE_DEFAUT, JOURS_DEFAUT, DUREE_MIN, DUREE_MAX, JOURS_MAX);

    private final PeriodeSoutenanceRepository periodes;
    private final CreneauRepository creneaux;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final PlanningRepository plannings;
    private final VerrouPublication verrou;
    private final GardeAnnee garde;

    public PeriodeService(PeriodeSoutenanceRepository periodes, CreneauRepository creneaux,
            PerimetreFilieres perimetre, AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            PlanningRepository plannings, VerrouPublication verrou, GardeAnnee garde) {
        this.garde = garde;
        this.verrou = verrou;
        this.periodes = periodes;
        this.creneaux = creneaux;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.plannings = plannings;
    }

    @Transactional(readOnly = true)
    public Periodes periodes(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        return new Periodes(annee.getLibelle(), annee.getDateDebut(), annee.getDateFin(), DEFAUTS,
                vues(perimetre.de(utilisateurId), annee));
    }

    public PeriodeFiliere definir(Long utilisateurId, Long filiereId, DemandePeriode demande) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        Reglages reglages = demande.reglages();
        verifier(reglages, annee);
        List<Plage> plages = reglages.creneaux();
        if (plages.isEmpty()) {
            throw refus("Ces réglages ne donnent aucun créneau : vérifiez les jours cochés, les heures et la durée.");
        }
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));

        verrou.garderPendantLaTransaction();
        PeriodeSoutenance periode = periodes.findByFiliereIdAndAnneeId(filiereId, annee.getId()).orElse(null);
        if (periode != null && plannings.findByFiliereIdAndAnneeId(filiereId, annee.getId())
                .filter(Planning::estPublie).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le planning de " + filiere.getCode()
                    + " est publié : la période de ses soutenances ne se modifie plus.");
        }
        if (periode == null) {
            periode = periodes.save(new PeriodeSoutenance(filiere, annee, reglages, auteur));
        } else {
            long existants = creneaux.countByPeriodeId(periode.getId());
            Planning planning = plannings.findByFiliereIdAndAnneeId(filiereId, annee.getId()).orElse(null);
            if (existants > 0 && !demande.remplacer()) {
                String suite = planning == null ? ""
                        : " et un planning brouillon de " + planning.getSoutenances().size()
                                + " soutenances, qui sera supprimé";
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La filière " + filiere.getCode() + " a déjà "
                        + existants + " créneaux" + suite + " : confirmez pour les remplacer.");
            }
            // Le planning brouillon utilise ces créneaux (H-11) : il part avec eux, après confirmation.
            if (planning != null) {
                plannings.delete(planning);
                plannings.flush();
            }
            garde.exiger(annee.getId());
            creneaux.supprimerDeLaPeriode(periode.getId());
            periode.regler(reglages, auteur);
        }
        PeriodeSoutenance p = periode;
        creneaux.saveAll(plages.stream().map(plage -> new Creneau(p, plage)).toList());
        creneaux.flush();
        return vues(List.of(filiere), annee).getFirst();
    }

    private static void verifier(Reglages r, AnneeUniversitaire annee) {
        if (r.dateFin().isBefore(r.dateDebut())) {
            throw refus("La date de fin doit suivre la date de début.");
        }
        if (r.dateDebut().isBefore(annee.getDateDebut()) || r.dateFin().isAfter(annee.getDateFin())) {
            throw refus("La période doit être comprise dans l'année " + annee.getLibelle() + " (du "
                    + Formats.date(annee.getDateDebut()) + " au " + Formats.date(annee.getDateFin()) + ").");
        }
        if (ChronoUnit.DAYS.between(r.dateDebut(), r.dateFin()) + 1 > JOURS_MAX) {
            throw refus("La période ne peut pas dépasser " + JOURS_MAX + " jours.");
        }
        if (!r.heureDebut().isBefore(r.heureFin())) {
            throw refus("L'heure de fin de la journée doit suivre l'heure de début.");
        }
        if (r.dureeMinutes() < DUREE_MIN || r.dureeMinutes() > DUREE_MAX) {
            throw refus("La durée d'une soutenance doit être comprise entre " + DUREE_MIN + " et " + DUREE_MAX
                    + " minutes.");
        }
        verifierPause(r);
    }

    private static void verifierPause(Reglages r) {
        if ((r.pauseDebut() == null) != (r.pauseFin() == null)) {
            throw refus("Indiquez le début et la fin de la pause de midi, ou aucun des deux.");
        }
        if (!r.avecPause()) {
            return;
        }
        if (!r.pauseDebut().isBefore(r.pauseFin())) {
            throw refus("La fin de la pause de midi doit suivre son début.");
        }
        if (r.pauseDebut().isBefore(r.heureDebut()) || r.pauseFin().isAfter(r.heureFin())) {
            throw refus("La pause de midi doit être comprise dans la journée de soutenances.");
        }
    }

    private List<PeriodeFiliere> vues(List<Filiere> liste, AnneeUniversitaire annee) {
        Map<Long, PeriodeSoutenance> parFiliere = periodes.findByAnneeId(annee.getId()).stream()
                .collect(Collectors.toMap(p -> p.getFiliere().getId(), Function.identity()));
        List<Long> ids = liste.stream().map(f -> parFiliere.get(f.getId())).filter(p -> p != null)
                .map(PeriodeSoutenance::getId).toList();
        Map<Long, List<CreneauVue>> creneauxParPeriode = creneaux.findByPeriodeIdInOrderByDateAscHeureDebutAsc(ids)
                .stream().collect(Collectors.groupingBy(c -> c.getPeriode().getId(),
                        Collectors.mapping(CreneauVue::de, Collectors.toList())));
        Map<Long, Integer> planifiees = plannings.findByAnneeId(annee.getId()).stream()
                .collect(Collectors.toMap(p -> p.getFiliere().getId(), p -> p.getSoutenances().size()));
        return liste.stream().map(f -> {
            PeriodeSoutenance p = parFiliere.get(f.getId());
            return new PeriodeFiliere(f.getId(), f.getCode(), f.getNom(), p == null ? null : PeriodeVue.de(p),
                    p == null ? List.of() : creneauxParPeriode.getOrDefault(p.getId(), List.of()),
                    planifiees.get(f.getId()));
        }).toList();
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }

    private static ResponseStatusException refus(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
