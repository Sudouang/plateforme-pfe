package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.evaluation.NotesDtos.CritereNote;
import td.insta.pfe.evaluation.NotesDtos.DemandeNote;
import td.insta.pfe.evaluation.NotesDtos.DemandeNotes;
import td.insta.pfe.evaluation.NotesDtos.FicheNotes;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.soutenance.MembreJury;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Notes du jury par critère (US-50). Seuls les membres du jury d'une soutenance publiée de l'année
 * active la notent, dès son heure de début, et chacun ne lit que ses propres notes. L'encadrant externe
 * invité ne note pas (H-32). Les notes partielles sont permises et restent modifiables jusqu'à leur
 * validation (US-52).
 */
@Service
@Transactional
public class NotesService {

    private static final DateTimeFormatter DEBUT = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm",
            Locale.FRENCH);

    private final NoteRepository notes;
    private final GrilleEvaluationRepository grilles;
    private final ValidationNotesRepository validations;
    private final EntityManager entityManager;
    private final Clock horloge;
    private final Journal journal;

    public NotesService(NoteRepository notes, GrilleEvaluationRepository grilles,
            ValidationNotesRepository validations, EntityManager entityManager, Clock horloge,
            Journal journal) {
        this.notes = notes;
        this.grilles = grilles;
        this.validations = validations;
        this.entityManager = entityManager;
        this.horloge = horloge;
        this.journal = journal;
    }

    @Transactional(readOnly = true)
    public FicheNotes lire(Long utilisateurId, Long soutenanceId) {
        MembreJury membre = place(utilisateurId, soutenanceId);
        Planning planning = membre.getSoutenance().getPlanning();
        GrilleEvaluation grille = grilles
                .findByFiliereIdAndAnneeId(planning.getFiliere().getId(), planning.getAnnee().getId()).orElse(null);
        return fiche(membre, grille, parCritere(membre));
    }

    /**
     * Enregistre les notes changées. La ligne du planning puis celle de la grille restent verrouillées
     * jusqu'à la fin de la transaction : la publication ne peut pas être retirée pendant la saisie, la
     * modification de la grille et la validation des notes passent avant ou après, et deux fenêtres du même
     * juré se suivent.
     */
    public FicheNotes enregistrer(Long utilisateurId, Long soutenanceId, DemandeNotes demande) {
        MembreJury membre = place(utilisateurId, soutenanceId);
        Planning planning = membre.getSoutenance().getPlanning();
        entityManager.refresh(planning, LockModeType.PESSIMISTIC_WRITE);
        // Relue sous le verrou : son compteur de notes est bien le dernier.
        entityManager.refresh(membre.getSoutenance());
        verifierModifiable(membre.getSoutenance());

        String code = planning.getFiliere().getCode();
        GrilleEvaluation grille = grilles
                .verrouiller(planning.getFiliere().getId(), planning.getAnnee().getId())
                .orElseThrow(() -> conflit("La filière " + code + " n'a pas encore de grille d'évaluation : "
                        + "contactez le responsable de la filière."));
        if (!Objects.equals(demande.versionGrille(), grille.getVersion())) {
            throw conflit("La grille de " + code + " a été modifiée depuis votre affichage : rechargez la page, "
                    + "puis saisissez vos notes.");
        }
        // Lues après les verrous : ce sont bien les dernières notes enregistrées.
        Map<Long, Note> actuelles = parCritere(membre);
        Changements changements = appliquer(membre, grille, actuelles, demande.notes());
        if (changements.aucun()) {
            return fiche(membre, grille, actuelles);
        }
        membre.getSoutenance().notesModifiees();
        notes.flush();
        Projet projet = membre.getSoutenance().getProjet();
        journal.noter(ActionJournal.NOTES_MODIFIEES, utilisateurId, planning.getAnnee(), code,
                projet.getSujet().getTitre() + " (" + Journal.noms(projet.getGroupe()) + ")", changements.enClair());
        return fiche(membre, grille, actuelles);
    }

    /** Les critères touchés, sans aucune note : le journal n'en garde jamais (US-55). */
    private record Changements(List<String> saisies, List<String> modifiees, List<String> effacees) {

        Changements() {
            this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        }

        boolean aucun() {
            return saisies.isEmpty() && modifiees.isEmpty() && effacees.isEmpty();
        }

        String enClair() {
            return Stream.of(partie("Notes saisies", saisies), partie("Notes modifiées", modifiees),
                    partie("Notes effacées", effacees)).filter(p -> !p.isEmpty()).collect(Collectors.joining(" "));
        }

        private static String partie(String titre, List<String> criteres) {
            return criteres.isEmpty() ? "" : titre + " : " + String.join(", ", criteres) + ".";
        }
    }

    private Changements appliquer(MembreJury membre, GrilleEvaluation grille, Map<Long, Note> actuelles,
            List<DemandeNote> demandes) {
        Map<Long, Critere> restants = grille.getCriteres().stream()
                .collect(Collectors.toMap(Critere::getId, Function.identity()));
        Instant maintenant = horloge.instant();
        Changements changements = new Changements();
        for (DemandeNote d : demandes) {
            Critere critere = restants.remove(d.critereId());
            if (critere == null) {
                throw refus("Un des critères envoyés ne fait pas partie de la grille, ou y figure deux fois : "
                        + "rechargez la page.");
            }
            if (d.valeur() != null && !Note.estValide(d.valeur())) {
                throw refus("La note du critère « " + critere.getLibelle()
                        + " » doit être comprise entre 0 et 20, par quarts de point (par exemple 12,25).");
            }
            Note note = actuelles.get(critere.getId());
            BigDecimal enregistree = note == null ? null : note.getValeur();
            if (egales(enregistree, d.valeur())) {
                continue;
            }
            if (!egales(enregistree, d.precedente())) {
                throw conflit("Votre note du critère « " + critere.getLibelle() + " » a changé dans une autre "
                        + "fenêtre ou sur un autre appareil : rechargez vos notes, puis refaites vos changements.");
            }
            if (d.valeur() == null) {
                notes.delete(actuelles.remove(critere.getId()));
                changements.effacees().add(critere.getLibelle());
            } else if (note == null) {
                actuelles.put(critere.getId(), notes.save(new Note(membre, critere, d.valeur(), maintenant)));
                changements.saisies().add(critere.getLibelle());
            } else {
                note.modifier(d.valeur(), maintenant);
                changements.modifiees().add(critere.getLibelle());
            }
        }
        return changements;
    }

    /** Le seul endroit qui décide si les notes se modifient. */
    private void verifierModifiable(Soutenance soutenance) {
        if (!soutenance.getPlanning().estPublie()) {
            throw introuvable();
        }
        if (!soutenance.estCommencee(horloge.instant())) {
            LocalDateTime debut = LocalDateTime.ofInstant(soutenance.debut(), Fuseau.TCHAD);
            throw conflit("La saisie des notes s'ouvrira le " + DEBUT.format(debut) + " (heure de N'Djamena).");
        }
        validations.findBySoutenanceIdAndActiveTrue(soutenance.getId()).ifPresent(v -> {
            throw conflit("Les notes de cette soutenance ont été validées le " + Formats.dateHeure(v.getValideeLe())
                    + " : elles ne se modifient plus. Votre saisie n'a pas été enregistrée.");
        });
    }

    /** 404 pour tous les autres cas : la réponse ne dit pas si la soutenance existe. */
    private MembreJury place(Long utilisateurId, Long soutenanceId) {
        return notes.placeDansLeJury(soutenanceId, utilisateurId).orElseThrow(NotesService::introuvable);
    }

    private Map<Long, Note> parCritere(MembreJury membre) {
        Map<Long, Note> resultat = new HashMap<>();
        notes.findByMembreId(membre.getId()).forEach(n -> resultat.put(n.getCritere().getId(), n));
        return resultat;
    }

    private FicheNotes fiche(MembreJury membre, GrilleEvaluation grille, Map<Long, Note> siennes) {
        Soutenance s = membre.getSoutenance();
        List<CritereNote> criteres = grille == null ? List.of()
                : grille.getCriteres().stream().map(c -> vue(c, siennes.get(c.getId()))).toList();
        List<String> etudiants = s.getProjet().getGroupe().getMembres().stream()
                .map(m -> nom(m.getEtudiant())).toList();
        return new FicheNotes(s.getId(), s.getPlanning().getFiliere().getCode(), s.getProjet().getSujet().getTitre(),
                etudiants, s.getCreneau().getDate(), s.getCreneau().getHeureDebut(), s.getCreneau().getHeureFin(),
                s.getSalle().getNom(), membre.getRole(), s.estCommencee(horloge.instant()),
                validations.findBySoutenanceIdAndActiveTrue(s.getId()).map(ValidationNotes::getValideeLe).orElse(null),
                grille == null ? null : grille.getVersion(), criteres);
    }

    private static CritereNote vue(Critere c, Note n) {
        return new CritereNote(c.getId(), c.getLibelle(), c.getPonderation(), n == null ? null : n.getValeur(),
                n == null ? null : n.getDateModification());
    }

    private static String nom(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    /** 12,5 et 12,50 sont la même note ; deux absences aussi. */
    private static boolean egales(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == null && b == null;
        }
        return a.compareTo(b) == 0;
    }

    private static ResponseStatusException introuvable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Cette soutenance n'existe pas, ou vous ne faites pas partie de son jury.");
    }

    private static ResponseStatusException refus(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
