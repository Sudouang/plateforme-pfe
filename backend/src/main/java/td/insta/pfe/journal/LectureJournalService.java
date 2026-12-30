package td.insta.pfe.journal;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeDtos.AnneeLue;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.journal.JournalDtos.LigneVue;
import td.insta.pfe.journal.JournalDtos.PageJournal;

/** Lecture du journal par l'administrateur (US-55), une année à la fois, archivée ou non. */
@Service
@Transactional(readOnly = true)
public class LectureJournalService {

    static final int TAILLE = 50;

    private final JournalRepository lignes;
    private final AnneeUniversitaireRepository annees;

    LectureJournalService(JournalRepository lignes, AnneeUniversitaireRepository annees) {
        this.lignes = lignes;
        this.annees = annees;
    }

    /** @param anneeId {@code null} pour l'année active ; sans année active, seul le choix est renvoyé */
    public PageJournal lire(Long anneeId, ActionJournal action, int page) {
        List<AnneeUniversitaire> toutes = annees.findAllByOrderByDateDebutDesc();
        List<AnneeLue> choix = toutes.stream().map(AnneeLue::de).toList();
        AnneeUniversitaire annee = toutes.stream()
                .filter(a -> anneeId == null ? a.isActive() : a.getId().equals(anneeId)).findFirst().orElse(null);
        int numero = Math.max(0, page);
        if (annee == null) {
            if (anneeId != null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Année universitaire introuvable.");
            }
            return new PageJournal(null, choix, lignes.ouvertLe(), List.of(), 0, numero, TAILLE);
        }
        Page<LigneJournal> lues = lignes.lire(annee.getId(), action, PageRequest.of(numero, TAILLE));
        return new PageJournal(AnneeLue.de(annee), choix, lignes.ouvertLe(),
                lues.stream().map(LigneVue::de).toList(), lues.getTotalElements(), numero, TAILLE);
    }
}
