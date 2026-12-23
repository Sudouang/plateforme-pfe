package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;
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

    private final DisponibiliteRepository disponibilites;
    private final CreneauRepository creneaux;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;

    public DisponibiliteService(DisponibiliteRepository disponibilites, CreneauRepository creneaux,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs) {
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

        if (!grille.isEmpty()) {
            disponibilites.supprimerLesJours(utilisateurId, annee.getId(), grille.keySet());
        }
        cochees.forEach((jour, debuts) -> Grille.fusionner(jour, debuts)
                .forEach(plage -> disponibilites.save(new Disponibilite(utilisateur, annee, plage))));
        disponibilites.flush();
        return vue(utilisateur, annee);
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
