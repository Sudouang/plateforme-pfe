package td.insta.pfe.reprise;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.reprise.EvenementsReprise.AvisReinscription;
import td.insta.pfe.reprise.EvenementsReprise.AvisReprise;

/** US-80 : étudiants et encadrant sont prévenus d'une reprise et de son annulation. */
class CourrielsRepriseTest {

    private static final String SIGNATURE = " – Plateforme PFE INSTA";

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsReprise envoi = new CourrielsReprise(courriels, "http://pfe.test/");

    @Test
    void previentLEtudiantEtSonBinome() {
        envoi.envoyer(avis(false, false, "Fatimé Ali"));
        verify(courriels).envoyerSecondaire(eq("abdel@insta.example"), eq("Projet de PFE repris en 2026-2027" + SIGNATURE),
                argThat(t -> t.contains("Bonjour Abdel") && t.contains("Votre projet de 2025-2026, « Capteurs », "
                        + "continue en 2026-2027. Encadrant : Idriss Saleh. En binôme avec : Fatimé Ali. "
                        + "Vous n'avez pas de vœux à classer.") && t.contains("http://pfe.test/jalons")));
        envoi.envoyer(new AvisReprise("hawa@insta.example", "Hawa", false, false, "RT", "Paie", "2026-2027",
                "2025-2026", "Idriss Saleh", null, false));
        verify(courriels).envoyerSecondaire(eq("hawa@insta.example"), eq("Projet de PFE repris en 2026-2027" + SIGNATURE),
                argThat(t -> !t.contains("En binôme")));
    }

    @Test
    void previentLEncadrantPuisLAnnulation() {
        envoi.envoyer(avis(true, false, "Abdel Mahamat et Fatimé Ali"));
        verify(courriels).envoyerSecondaire(eq("abdel@insta.example"), eq("Projet de PFE repris en 2026-2027" + SIGNATURE),
                argThat(t -> t.contains("Vous encadrez en 2026-2027 un projet de RT commencé en 2025-2026 et pas "
                        + "encore soutenu : « Capteurs », par Abdel Mahamat et Fatimé Ali.")));
        envoi.envoyer(avis(true, true, "Abdel Mahamat"));
        verify(courriels).envoyerSecondaire(eq("abdel@insta.example"),
                eq("Reprise d'un projet de PFE annulée" + SIGNATURE),
                argThat(t -> t.contains("La reprise du projet « Capteurs » (Abdel Mahamat) en 2026-2027 a été "
                        + "annulée. Le projet de 2025-2026 reste inchangé.")));
    }

    @Test
    void lAnnulationDUnProjetAnterieurNeCitePasDAncienProjet() {
        envoi.envoyer(new AvisReprise("hawa@insta.example", "Hawa", false, true, "RT", "Paie", "2026-2027",
                "2023-2024", "Idriss Saleh", null, true));
        verify(courriels).envoyerSecondaire(eq("hawa@insta.example"),
                eq("Reprise d'un projet de PFE annulée" + SIGNATURE), argThat(t -> !t.contains("reste inchangé")));
    }

    @Test
    void previentLEtudiantReinscritPuisLAnnulation() {
        envoi.envoyer(new AvisReinscription("abdel@insta.example", "Abdel", false, "RT", "2026-2027"));
        verify(courriels).envoyerSecondaire(eq("abdel@insta.example"),
                eq("Réinscription au PFE de 2026-2027" + SIGNATURE),
                argThat(t -> t.contains("Vous prenez un nouveau sujet") && t.contains("http://pfe.test/voeux")));
        envoi.envoyer(new AvisReinscription("abdel@insta.example", "Abdel", true, "RT", "2026-2027"));
        verify(courriels).envoyerSecondaire(eq("abdel@insta.example"), eq("Réinscription annulée" + SIGNATURE),
                argThat(t -> t.contains("Votre réinscription au PFE de 2026-2027 en RT a été annulée.")));
    }

    private static AvisReprise avis(boolean encadrant, boolean annulee, String etudiants) {
        return new AvisReprise("abdel@insta.example", "Abdel", encadrant, annulee, "RT", "Capteurs", "2026-2027",
                "2025-2026", "Idriss Saleh", etudiants, false);
    }
}
