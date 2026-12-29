package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.soutenance.DisponibiliteDtos.CaseCochee;
import td.insta.pfe.soutenance.DisponibiliteDtos.DemandeDisponibilites;
import td.insta.pfe.soutenance.DisponibiliteDtos.JourGrille;
import td.insta.pfe.soutenance.DisponibiliteDtos.MesDisponibilites;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Disponibilités de chacun pour les soutenances de l'année active (US-40, BF-17) : enseignants,
 * responsables de filière et encadrants externes, chacun pour soi seulement.
 *
 * <p>La grille couvre les jours et les heures des créneaux de toutes les filières ; la saisie est
 * enregistrée en plages horaires communes à toutes les filières (H-12). Les dates passées restent
 * acceptées : l'année active peut être déjà avancée.
 */
@Service
@Transactional
public class DisponibiliteService {

    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H 'h' mm");

    private final DisponibiliteRepository disponibilites;
    private final CreneauRepository creneaux;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final SoutenanceRepository soutenances;
    private final VerrouPublication verrou;
    private final GardeAnnee garde;

    public DisponibiliteService(DisponibiliteRepository disponibilites, CreneauRepository creneaux,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs, SoutenanceRepository soutenances,
            VerrouPublication verrou, GardeAnnee garde) {
        this.garde = garde;
        this.soutenances = soutenances;
        this.verrou = verrou;
        this.disponibilites = disponibilites;
        this.creneaux = creneaux;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
    }

    @Transactional(readOnly = true)
    public MesDisponibilites mes(Long utilisateurId) {
        return vue(utilisateur(utilisateurId), anneeActive());
    }

    /**
     * Remplace la saisie sur les jours de la grille par les cases cochées. Les plages des autres
     * jours (hors des périodes actuelles) sont conservées.
     */
    public MesDisponibilites enregistrer(Long utilisateurId, DemandeDisponibilites demande) {
        Utilisateur utilisateur = utilisateur(utilisateurId);
        AnneeUniversitaire annee = anneeActive();
        SortedMap<LocalDate, List<LocalTime>> grille = grille(annee);

        Map<LocalDate, List<LocalTime>> cochees = new TreeMap<>();
        for (CaseCochee c : demande.cases()) {
            List<LocalTime> jour = grille.get(c.date());
            if (jour == null || !jour.contains(c.debut())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le créneau du "
                        + Formats.date(c.date()) + " à " + c.debut() + " n'est pas proposé : rechargez la page.");
            }
            cochees.computeIfAbsent(c.date(), d -> new ArrayList<>()).add(c.debut());
        }

        verrou.garderPendantLaTransaction();
        refuserSiSoutenancePubliee(utilisateurId, annee, grille, cochees);
        if (!grille.isEmpty()) {
            garde.exiger(annee.getId());
            disponibilites.supprimerLesJours(utilisateurId, annee.getId(), grille.keySet());
        }
        cochees.forEach((jour, debuts) -> Grille.fusionner(jour, debuts)
                .forEach(plage -> disponibilites.save(new Disponibilite(utilisateur, annee, plage))));
        disponibilites.flush();
        return vue(utilisateur, annee);
    }

    /**
     * US-45 : une disponibilité qui couvre une soutenance publiée où la personne siège ne se retire
     * pas. Seuls les jours de la grille sont remplacés ; les autres cases restent modifiables.
     */
    private void refuserSiSoutenancePubliee(Long utilisateurId, AnneeUniversitaire annee,
            SortedMap<LocalDate, List<LocalTime>> grille, Map<LocalDate, List<LocalTime>> cochees) {
        for (Soutenance s : soutenances.publieesOuSiege(utilisateurId, annee.getId())) {
            Plage plage = s.getCreneau().plage();
            boolean couverte = !grille.containsKey(plage.date()) || Grille.fusionner(plage.date(),
                    cochees.getOrDefault(plage.date(), List.of())).stream().anyMatch(p -> p.contient(plage));
            if (!couverte) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Vous siégez au jury de la soutenance « "
                        + s.getProjet().getSujet().getTitre() + " », le " + Formats.date(plage.date()) + " à "
                        + plage.debut().format(HEURE) + " (" + s.getSalle().getNom() + "), et son planning est publié : "
                        + "gardez cette disponibilité cochée, ou contactez le responsable de la filière "
                        + s.getPlanning().getFiliere().getCode() + ". Vos autres cases restent modifiables.");
            }
        }
    }

    private MesDisponibilites vue(Utilisateur utilisateur, AnneeUniversitaire annee) {
        SortedMap<LocalDate, List<LocalTime>> grille = grille(annee);
        List<Plage> plages = disponibilites
                .findByUtilisateurIdAndAnneeIdOrderByDateAscHeureDebutAsc(utilisateur.getId(), annee.getId())
                .stream().map(Disponibilite::plage).toList();

        List<JourGrille> jours = new ArrayList<>();
        grille.forEach((jour, debuts) -> jours.add(new JourGrille(jour, debuts, debuts.stream()
                .filter(debut -> plages.stream().anyMatch(p -> p.contient(Grille.laCase(jour, debut))))
                .toList())));
        int ignorees = (int) plages.stream().filter(p -> grille.getOrDefault(p.date(), List.of()).stream()
                .noneMatch(debut -> p.contient(Grille.laCase(p.date(), debut)))).count();
        return new MesDisponibilites(annee.getLibelle(), utilisateur.getRole() == Role.ENCADRANT_EXTERNE,
                Grille.PAS_MINUTES, jours, ignorees);
    }

    private SortedMap<LocalDate, List<LocalTime>> grille(AnneeUniversitaire annee) {
        return Grille.cases(creneaux.findByPeriodeAnneeIdOrderByDateAscHeureDebutAsc(annee.getId()).stream()
                .map(Creneau::plage).toList());
    }

    private Utilisateur utilisateur(Long id) {
        return utilisateurs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }
}
