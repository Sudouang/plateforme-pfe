package td.insta.pfe.reunion;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.reunion.ReunionDtos.ReunionConsignee;
import td.insta.pfe.reunion.ReunionDtos.TacheAnnoncee;

/** US-30 : chaque membre du groupe reçoit le compte rendu de la réunion consignée. */
class CourrielsReunionsTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsReunions envoi = new CourrielsReunions(courriels, "http://pfe.test/");

    @Test
    void annonceLeResumeEtLesTaches() {
        envoi.envoyer(new ReunionConsignee("rt-001@insta.example", "Ali", "Hawa Ahmat", "Supervision d'un réseau",
                LocalDate.of(2026, 3, 4), "Plan du rapport validé.", List.of(
                        new TacheAnnoncee("Rédiger la conception", LocalDate.of(2026, 3, 11)),
                        new TacheAnnoncee("Installer le banc de test", null))));
        verify(courriels).envoyerSecondaire(eq("rt-001@insta.example"),
                eq("Réunion du 4 mars 2026 – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Ali") && t.contains("Hawa Ahmat a consigné la réunion du 4 mars "
                        + "2026 sur votre projet « Supervision d'un réseau ».")
                        && t.contains("Résumé :\nPlan du rapport validé.")
                        && t.contains("Tâches à mener :\n- Rédiger la conception (pour le 11 mars 2026)\n"
                                + "- Installer le banc de test\n")
                        && t.contains("http://pfe.test/reunions")));
    }

    @Test
    void signaleUneReunionSansTache() {
        envoi.envoyer(new ReunionConsignee("rt-002@insta.example", "Fatimé", "Hawa Ahmat", "Supervision d'un réseau",
                LocalDate.of(2026, 1, 15), "Point d'étape.", List.of()));
        verify(courriels).envoyerSecondaire(eq("rt-002@insta.example"),
                eq("Réunion du 15 janvier 2026 – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Aucune tâche n'a été fixée.") && !t.contains("Tâches à mener")));
    }
}
