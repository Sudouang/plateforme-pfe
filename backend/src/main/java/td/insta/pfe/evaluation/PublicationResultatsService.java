package td.insta.pfe.evaluation;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;
import td.insta.pfe.evaluation.PublicationResultatsDtos.ApercuPublication;
import td.insta.pfe.evaluation.PublicationResultatsDtos.DemandePublication;
import td.insta.pfe.evaluation.PublicationResultatsDtos.ProjetNonPublie;
import td.insta.pfe.evaluation.PublicationResultatsDtos.ProjetVu;
import td.insta.pfe.evaluation.PublicationResultatsDtos.PublicationFaite;
import td.insta.pfe.evaluation.PublicationResultatsDtos.Raison;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.PlanningRepository;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.soutenance.SoutenanceNonPlacee;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Publication, en une fois, des résultats validés d'une filière (US-52, BF-24). Les soutenances pas
 * encore validées, sans note finale ou non placées ne bloquent pas les autres : elles se publient plus
 * tard, et seuls les étudiants nouvellement concernés sont alors prévenus. Une publication ne s'annule
 * pas (H-41).
 *
 * <p>Un responsable qui siège dans un jury peut publier : chaque note a déjà été validée par une personne
 * qui n'y siège pas (H-42).
 *
 * <p>Le verrou est celui de la saisie et de la validation, la ligne du planning : une annulation et une
 * publication simultanées se suivent.
 */
@Service
@Transactional
public class PublicationResultatsService {

    private static final Logger LOG = LoggerFactory.getLogger(PublicationResultatsService.class);

    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final PlanningRepository plannings;
    private final ResultatsService resultats;
    private final ValidationNotesRepository validations;
    private final ApplicationEventPublisher evenements;
    private final EntityManager entityManager;
    private final Clock horloge;
    private final Journal journal;

    PublicationResultatsService(PerimetreFilieres perimetre, AnneeUniversitaireRepository annees,
            PlanningRepository plannings, ResultatsService resultats, ValidationNotesRepository validations,
            ApplicationEventPublisher evenements, EntityManager entityManager, Clock horloge,
            Journal journal) {
        this.perimetre = perimetre;
        this.annees = annees;
        this.plannings = plannings;
        this.resultats = resultats;
        this.validations = validations;
        this.evenements = evenements;
        this.entityManager = entityManager;
        this.horloge = horloge;
        this.journal = journal;
    }

    @Transactional(readOnly = true)
    public ApercuPublication apercu(Long utilisateurId, Long filiereId) {
        return apercu(tri(utilisateurId, planning(utilisateurId, filiereId)));
    }

    public PublicationFaite publier(Long utilisateurId, Long filiereId, DemandePublication demande) {
        Planning planning = planning(utilisateurId, filiereId);
        entityManager.refresh(planning, LockModeType.PESSIMISTIC_WRITE);
        verifierPublie(planning);
        // Lu après le verrou : ce sont bien les dernières notes et les dernières validations.
        Tri tri = tri(utilisateurId, planning);
        ApercuPublication apercu = apercu(tri);
        if (!apercu.liste().equals(demande.liste())) {
            throw conflit("La liste des résultats à publier a changé depuis votre affichage : rien n'a été publié. "
                    + "Vérifiez la nouvelle liste avant de publier.");
        }
        String code = planning.getFiliere().getCode();
        if (tri.aPublier().isEmpty()) {
            throw conflit("Aucun résultat à publier pour " + code + " : validez d'abord les notes d'au moins une "
                    + "soutenance.");
        }
        Utilisateur auteur = entityManager.getReference(Utilisateur.class, utilisateurId);
        Instant maintenant = horloge.instant();
        Map<Long, ValidationNotes> enCours = validations.desPlannings(List.of(planning.getId())).stream()
                .filter(ValidationNotes::estActive)
                .collect(Collectors.toMap(v -> v.getSoutenance().getId(), Function.identity()));
        for (Soutenance s : tri.aPublier()) {
            enCours.get(s.getId()).publier(auteur, maintenant);
            Projet projet = s.getProjet();
            etudiants(projet).filter(Utilisateur::isActif).forEach(e -> evenements.publishEvent(
                    new ResultatPublie(e.getEmail(), e.getPrenom(), projet.getSujet().getTitre())));
        }
        validations.flush();
        journal.noter(ActionJournal.RESULTATS_PUBLIES, utilisateurId, planning.getAnnee(), code,
                planning.getFiliere().getNom(), Journal.nombre(tri.aPublier().size(), "soutenance") + ".");
        LOG.info("Résultats de {} publiés : {} soutenance(s), {} étudiant(s) à prévenir.", code,
                tri.aPublier().size(), apercu.aPrevenir());
        return new PublicationFaite(tri.aPublier().size(), apercu.aPrevenir(), apercu.nonPrevenus());
    }

    /** Le planning publié de la filière pour l'année active. */
    private Planning planning(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = annees.findByActiveTrue()
                .orElseThrow(() -> conflit("Aucune année universitaire n'est active."));
        Planning planning = plannings.findByFiliereIdAndAnneeId(filiereId, annee.getId())
                .orElseThrow(() -> planningNonPublie(filiere));
        verifierPublie(planning);
        return planning;
    }

    private static void verifierPublie(Planning planning) {
        if (!planning.estPublie()) {
            throw planningNonPublie(planning.getFiliere());
        }
    }

    /** Les soutenances et les projets du planning, répartis entre publiés, à publier et laissés de côté. */
    private record Tri(List<Soutenance> aPublier, List<ProjetNonPublie> nonPublies, int dejaPublies, String liste) {
    }

    private Tri tri(Long utilisateurId, Planning planning) {
        Map<Long, Soutenance> parId = planning.getSoutenances().stream()
                .collect(Collectors.toMap(Soutenance::getId, Function.identity()));
        List<Soutenance> aPublier = new ArrayList<>();
        List<ProjetNonPublie> nonPublies = new ArrayList<>();
        // La liste ne contient que des identifiants et des raisons, jamais une note.
        List<String> liste = new ArrayList<>();
        int dejaPublies = 0;
        for (ResultatSoutenance r : resultats.duPlanning(utilisateurId, planning)) {
            if (r.validation() == null) {
                Raison raison = r.noteFinale() == null ? Raison.NOTE_MANQUANTE : Raison.NON_VALIDEE;
                nonPublies.add(new ProjetNonPublie(r.projet(), r.etudiants(), raison, r.notesSaisies(),
                        r.notesAttendues()));
                liste.add("s" + r.id() + raison);
            } else if (r.validation().publieeLe() != null) {
                dejaPublies++;
            } else {
                aPublier.add(parId.get(r.id()));
                liste.add("v" + r.validation().id());
            }
        }
        for (SoutenanceNonPlacee n : planning.getNonPlacees()) {
            Projet p = n.getProjet();
            nonPublies.add(new ProjetNonPublie(p.getSujet().getTitre(), noms(p), Raison.NON_PLACEE, 0, 0));
            liste.add("p" + p.getId());
        }
        return new Tri(aPublier, nonPublies, dejaPublies, String.join(",", liste));
    }

    private static ApercuPublication apercu(Tri tri) {
        List<Utilisateur> concernes = tri.aPublier().stream().flatMap(s -> etudiants(s.getProjet())).toList();
        List<String> nonPrevenus = concernes.stream().filter(e -> !e.isActif())
                .map(PublicationResultatsService::nom).toList();
        return new ApercuPublication(tri.liste(), tri.aPublier().stream()
                .map(s -> new ProjetVu(s.getProjet().getSujet().getTitre(), noms(s.getProjet()))).toList(),
                tri.nonPublies(), tri.dejaPublies(), concernes.size() - nonPrevenus.size(), nonPrevenus);
    }

    private static Stream<Utilisateur> etudiants(Projet p) {
        return p.getGroupe().getMembres().stream().map(MembreGroupe::getEtudiant);
    }

    private static List<String> noms(Projet p) {
        return etudiants(p).map(PublicationResultatsService::nom).toList();
    }

    private static String nom(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    private static ResponseStatusException planningNonPublie(Filiere f) {
        return conflit("Le planning des soutenances de " + f.getCode() + " n'est pas publié : il n'y a aucun résultat "
                + "à publier.");
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
