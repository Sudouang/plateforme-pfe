package td.insta.pfe.sujet;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.sujet.SujetService.SujetDecide;

/** US-16 : l'auteur reçoit la décision par e-mail, avec le motif en cas de refus. */
class CourrielsSujetsTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsSujets envoi = new CourrielsSujets(courriels, "http://pfe.test/");

    @Test
    void annonceLaValidation() {
        envoi.envoyerDecision(new SujetDecide(7L, "Suivi des stocks", "o.brahim@insta.td", "Brahim", true, null));
        verify(courriels).envoyer(eq("o.brahim@insta.td"), eq("Sujet validé – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Brahim") && t.contains("« Suivi des stocks » a été validé")
                        && t.contains("http://pfe.test/sujets/7")));
    }

    @Test
    void annonceLeRefusAvecSonMotif() {
        envoi.envoyerDecision(new SujetDecide(7L, "Suivi des stocks", "o.brahim@insta.td", "Brahim", false,
                "Objectifs trop vagues."));
        verify(courriels).envoyer(eq("o.brahim@insta.td"), eq("Sujet refusé – Plateforme PFE INSTA"),
                argThat(t -> t.contains("a été refusé") && t.contains("Objectifs trop vagues.")
                        && t.contains("http://pfe.test/sujets/7")));
    }
}
