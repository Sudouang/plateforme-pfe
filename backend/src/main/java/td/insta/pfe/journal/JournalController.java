package td.insta.pfe.journal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.journal.JournalDtos.PageJournal;

/** Journal des actions sensibles (US-55) : lecture seule, réservée au rôle ADMINISTRATEUR. */
@RestController
@RequestMapping("/api/admin/journal")
public class JournalController {

    private final LectureJournalService service;

    JournalController(LectureJournalService service) {
        this.service = service;
    }

    @GetMapping
    public PageJournal lire(@RequestParam(required = false) Long anneeId,
            @RequestParam(required = false) ActionJournal action, @RequestParam(defaultValue = "0") int page) {
        return service.lire(anneeId, action, page);
    }
}
