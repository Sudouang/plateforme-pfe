package td.insta.pfe.voeu;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.voeu.VoeuxService.VoeuxModifies;

/** US-22 : un membre d'un binôme reçoit le nouveau classement quand l'autre modifie leurs vœux. */
class CourrielsVoeuxTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsVoeux envoi = new CourrielsVoeux(courriels, "http://pfe.test/");

    @Test
    void annonceLeNouveauClassement() {
        envoi.envoyerModification(new VoeuxModifies("b.abakar@insta.example", "Brahim", "Fatimé Haroun",
                List.of("Suivi des stages", "Plateforme de covoiturage")));
        verify(courriels).envoyerSecondaire(eq("b.abakar@insta.example"),
                eq("Vœux modifiés par votre binôme – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Brahim") && t.contains("Fatimé Haroun a modifié vos vœux")
                        && t.contains("1. Suivi des stages\n2. Plateforme de covoiturage")
                        && t.contains("http://pfe.test/voeux")));
    }
}
