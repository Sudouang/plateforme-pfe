package td.insta.pfe.evaluation;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import td.insta.pfe.evaluation.NotesDtos.DemandeNotes;
import td.insta.pfe.evaluation.NotesDtos.FicheNotes;

/** US-50 : un membre du jury lit et saisit ses propres notes, d'après son jeton. */
@RestController
@RequestMapping("/api/soutenances/{soutenanceId}/mes-notes")
public class NotesController {

    private final NotesService service;

    public NotesController(NotesService service) {
        this.service = service;
    }

    @GetMapping
    public FicheNotes lire(@PathVariable Long soutenanceId, @AuthenticationPrincipal Jwt jwt) {
        return service.lire(Long.valueOf(jwt.getSubject()), soutenanceId);
    }

    @PutMapping
    public FicheNotes enregistrer(@PathVariable Long soutenanceId, @Valid @RequestBody DemandeNotes demande,
            @AuthenticationPrincipal Jwt jwt) {
        return service.enregistrer(Long.valueOf(jwt.getSubject()), soutenanceId, demande);
    }
}
