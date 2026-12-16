package td.insta.pfe.binome;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
import td.insta.pfe.courriel.CourrielService;

/** US-20 : l'étudiant invité reçoit un e-mail avec le lien vers sa page « Mon binôme ». */
class CourrielsBinomeTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsBinome envoi = new CourrielsBinome(courriels, "http://pfe.test/");

    @Test
    void annonceLInvitation() {
        envoi.envoyerInvitation(new InvitationEnvoyee("b.abakar@insta.example", "Brahim", "Fatimé Haroun"));
        verify(courriels).envoyer(eq("b.abakar@insta.example"), eq("Invitation à former un binôme – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Brahim") && t.contains("Fatimé Haroun vous invite")
                        && t.contains("http://pfe.test/binome")));
    }
}
