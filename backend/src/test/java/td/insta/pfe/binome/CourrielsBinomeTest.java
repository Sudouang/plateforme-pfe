package td.insta.pfe.binome;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import td.insta.pfe.binome.BinomeService.InvitationCaduque;
import td.insta.pfe.binome.BinomeService.InvitationEnvoyee;
import td.insta.pfe.binome.BinomeService.ReponseInvitation;
import td.insta.pfe.binome.RegleBinomeService.InvitationAnnulee;
import td.insta.pfe.courriel.CourrielService;

/**
 * US-20 : l'étudiant invité reçoit un e-mail avec le lien vers sa page « Mon binôme » ; l'auteur
 * d'une invitation annulée parce que sa filière interdit les binômes en est prévenu.
 */
class CourrielsBinomeTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsBinome envoi = new CourrielsBinome(courriels, "http://pfe.test/");

    @Test
    void annonceLInvitation() {
        envoi.envoyerInvitation(new InvitationEnvoyee("b.abakar@insta.example", "Brahim", "Fatimé Haroun"));
        verify(courriels).envoyerSecondaire(eq("b.abakar@insta.example"),
                eq("Invitation à former un binôme – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Brahim") && t.contains("Fatimé Haroun vous invite")
                        && t.contains("http://pfe.test/binome")));
    }

    @Test
    void annonceLAnnulationDUneInvitation() {
        envoi.envoyerAnnulation(new InvitationAnnulee("a.haggar@insta.example", "Ali", "Fatimé Ahmat", "RT",
                "2025-2026"));
        verify(courriels).envoyerSecondaire(eq("a.haggar@insta.example"),
                eq("Invitation annulée – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Ali") && t.contains("Votre invitation à Fatimé Ahmat a été annulée")
                        && t.contains("en filière RT pour l'année 2025-2026") && t.contains("http://pfe.test/binome")));
    }

    @Test
    void annonceLAcceptation() {
        envoi.envoyerReponse(new ReponseInvitation("f.haroun@insta.example", "Fatimé", "Brahim Abakar", true, null));
        verify(courriels).envoyerSecondaire(eq("f.haroun@insta.example"),
                eq("Invitation acceptée – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Fatimé") && t.contains("Brahim Abakar a accepté votre invitation")
                        && t.contains("http://pfe.test/binome")));
    }

    @Test
    void annonceLeRefusAvecOuSansMotif() {
        envoi.envoyerReponse(new ReponseInvitation("f.haroun@insta.example", "Fatimé", "Brahim Abakar", false,
                "Je travaille déjà avec Zara."));
        verify(courriels).envoyerSecondaire(eq("f.haroun@insta.example"),
                eq("Invitation déclinée – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Brahim Abakar a décliné votre invitation")
                        && t.contains("« Je travaille déjà avec Zara. »")));
        envoi.envoyerReponse(new ReponseInvitation("z.mahamat@insta.example", "Zara", "Yacoub Ali", false, null));
        verify(courriels).envoyerSecondaire(eq("z.mahamat@insta.example"),
                eq("Invitation déclinée – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Yacoub Ali a décliné votre invitation à former un binôme.")
                        && !t.contains("«")));
    }

    @Test
    void annonceUneInvitationCaduque() {
        envoi.envoyerCaducite(new InvitationCaduque("m.saleh@insta.example", "Moussa", "L'invitation de Brahim "
                + "Abakar n'est plus valable : Brahim Abakar a formé un binôme avec Fatimé Haroun."));
        verify(courriels).envoyerSecondaire(eq("m.saleh@insta.example"),
                eq("Invitation retirée – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Moussa") && t.contains("n'est plus valable")
                        && t.contains("http://pfe.test/binome")));
    }
}
