package td.insta.pfe.evaluation;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.MotifInterne;
import td.insta.pfe.evaluation.ResultatsDtos.DemandeAnnulation;
import td.insta.pfe.evaluation.ResultatsDtos.DemandeValidation;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Validation des notes d'une soutenance et son annulation (US-52, BF-24). Le responsable de la filière
 * ou l'administrateur fige la note finale ; plus aucun juré ne modifie alors ses notes. Une erreur se
 * corrige en annulant la validation, avec un motif interne, tant que le résultat n'est pas publié.
 *
 * <p>Celui qui siège dans le jury ne décide pas pour cette soutenance. La règle regarde le jury, pas le
 * rôle : un enseignant déjà juré peut devenir administrateur.
 *
 * <p>La ligne du planning est verrouillée d'abord, comme pour la saisie des notes ({@link NotesService}) :
 * une saisie et une validation simultanées se suivent, et la seconde voit toujours l'effet de la première.
 */
@Service
@Transactional
public class ValidationNotesService {

    private static final Logger LOG = LoggerFactory.getLogger(ValidationNotesService.class);

    private final ValidationNotesRepository validations;
    private final ResultatsService resultats;
    private final EntityManager entityManager;
    private final Clock horloge;
    private final Journal journal;

    public ValidationNotesService(ValidationNotesRepository validations, ResultatsService resultats,
            EntityManager entityManager, Clock horloge, Journal journal) {
        this.validations = validations;
        this.resultats = resultats;
        this.entityManager = entityManager;
        this.horloge = horloge;
        this.journal = journal;
    }

    public ResultatSoutenance valider(Long utilisateurId, Long soutenanceId, DemandeValidation demande) {
        Soutenance soutenance = verrouiller(utilisateurId, soutenanceId);
        validations.findBySoutenanceIdAndActiveTrue(soutenanceId).ifPresent(v -> {
            throw conflit("Les notes de cette soutenance sont déjà validées, depuis le "
                    + Formats.dateHeure(v.getValideeLe()) + ".");
        });
        if (soutenance.getVersionNotes() != demande.versionNotes()) {
            throw conflit("Une note a changé depuis votre affichage : rien n'a été validé. Vérifiez la note finale "
                    + "avant de valider.");
        }
        ResultatSoutenance resultat = resultats.resultat(utilisateurId, soutenance);
        if (resultat.noteFinale() == null) {
            throw conflit("Validation impossible : il n'y a pas encore de note finale (" + resultat.notesSaisies()
                    + " sur " + resultat.notesAttendues() + " notes saisies).");
        }
        validations.saveAndFlush(new ValidationNotes(soutenance, resultat.noteFinale(), auteur(utilisateurId),
                horloge.instant()));
        journaliser(ActionJournal.NOTES_VALIDEES, utilisateurId, soutenance);
        LOG.info("Notes de la soutenance {} validées.", soutenanceId);
        return resultats.resultat(utilisateurId, soutenance);
    }

    public ResultatSoutenance annuler(Long utilisateurId, Long soutenanceId, DemandeAnnulation demande) {
        String motif = MotifInterne.verifier(demande.motif(), "de l'annulation");
        Soutenance soutenance = verrouiller(utilisateurId, soutenanceId);
        // L'identifiant de la validation affichée : jamais une autre, faite entre-temps.
        ValidationNotes validation = validations.findBySoutenanceIdAndActiveTrue(soutenanceId)
                .filter(v -> v.getId().equals(demande.validationId()))
                .orElseThrow(() -> conflit("Cette validation a déjà été annulée depuis votre affichage : rien n'a "
                        + "changé."));
        if (validation.getPublieeLe() != null) {
            throw conflit("Le résultat de cette soutenance a été publié le "
                    + Formats.dateHeure(validation.getPublieeLe()) + " : la validation ne s'annule plus.");
        }
        validation.annuler(auteur(utilisateurId), motif, horloge.instant());
        validations.flush();
        // Le motif n'est jamais journalisé : il est interne.
        journaliser(ActionJournal.VALIDATION_ANNULEE, utilisateurId, soutenance);
        LOG.info("Validation des notes de la soutenance {} annulée.", soutenanceId);
        return resultats.resultat(utilisateurId, soutenance);
    }

    private void journaliser(ActionJournal action, Long utilisateurId, Soutenance soutenance) {
        Planning planning = soutenance.getPlanning();
        Projet projet = soutenance.getProjet();
        journal.noter(action, utilisateurId, planning.getAnnee(), planning.getFiliere().getCode(),
                projet.getSujet().getTitre() + " (" + Journal.noms(projet.getGroupe()) + ")", null);
    }

    /** La soutenance du périmètre, relue sous le verrou du planning, si cette personne peut décider pour elle. */
    private Soutenance verrouiller(Long utilisateurId, Long soutenanceId) {
        Soutenance soutenance = resultats.soutenance(utilisateurId, soutenanceId);
        Planning planning = soutenance.getPlanning();
        entityManager.refresh(planning, LockModeType.PESSIMISTIC_WRITE);
        entityManager.refresh(soutenance);
        if (!planning.estPublie() || !planning.getAnnee().isActive()) {
            throw conflit("Le planning de cette soutenance n'est pas publié pour l'année active : ses notes ne se "
                    + "valident pas.");
        }
        if (soutenance.getMembres().stream().anyMatch(m -> m.getUtilisateur().getId().equals(utilisateurId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vous faites partie de ce jury : une autre "
                    + "personne doit valider les notes de cette soutenance ou annuler leur validation.");
        }
        return soutenance;
    }

    private Utilisateur auteur(Long utilisateurId) {
        return entityManager.getReference(Utilisateur.class, utilisateurId);
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
