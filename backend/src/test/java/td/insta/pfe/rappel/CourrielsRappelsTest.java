package td.insta.pfe.rappel;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;

/** US-33 : le rappel d'échéance est un e-mail important, toujours envoyé. */
class CourrielsRappelsTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsRappels envoi = new CourrielsRappels(courriels, "http://pfe.test/");

    @Test
    void annonceLEcheanceEtLeProjetSansDepot() {
        envoi.envoyer(new EcheanceProche("rt-001@insta.example", "Ali", "Supervision d'un réseau",
                "Cahier des charges", LocalDate.of(2027, 1, 15), 3));
        verify(courriels).envoyer(eq("rt-001@insta.example"),
                eq("Échéance le 15 janvier 2027 : Cahier des charges – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Ali") && t.contains("est le 15 janvier 2027, dans 3 jours")
                        && t.contains("« Supervision d'un réseau » n'a encore déposé aucun livrable")
                        && t.contains("http://pfe.test/jalons")));
    }

    @Test
    void laVeilleDitDemain() {
        envoi.envoyer(new EcheanceProche("rt-003@insta.example", "Moussa", "Annuaire du campus", "Conception",
                LocalDate.of(2027, 2, 1), 1));
        verify(courriels).envoyer(eq("rt-003@insta.example"), argThat(o -> o.startsWith("Échéance le 1 février")),
                argThat(t -> t.contains("est le 1 février 2027, demain")));
    }
}
