package td.insta.pfe.livrable;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.livrable.LivrableDtos.LivrableDepose;
import td.insta.pfe.livrable.LivrableDtos.LivrableRelu;

/**
 * US-27 : l'encadrant et le camarade de binôme apprennent qu'un livrable a été déposé ; US-29 : le
 * groupe apprend que l'encadrant l'a relu.
 */
class CourrielsLivrablesTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsLivrables envoi = new CourrielsLivrables(courriels, "http://pfe.test/");

    @Test
    void annonceUnPremierDepotALEncadrant() {
        envoi.envoyer(new LivrableDepose("h.ahmat@insta.example", "Hawa", true, "Ali Haggar",
                "Supervision d'un réseau", "Conception", 1, "conception.pdf", false));
        verify(courriels).envoyerSecondaire(eq("h.ahmat@insta.example"),
                eq("Livrable déposé : Conception – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Hawa") && t.contains("Ali Haggar a déposé le livrable « Conception » "
                        + "du projet « Supervision d'un réseau » que vous encadrez.")
                        && t.contains("Fichier : conception.pdf") && !t.contains("date limite")
                        && t.contains("http://pfe.test/jalons")));
    }

    @Test
    void annonceUneNouvelleVersionEnRetardAuBinome() {
        envoi.envoyer(new LivrableDepose("rt-002@insta.example", "Fatimé", false, "Ali Haggar",
                "Supervision d'un réseau", "Conception", 3, "conception-v3.pdf", true));
        verify(courriels).envoyerSecondaire(eq("rt-002@insta.example"),
                eq("Livrable déposé : Conception (en retard) – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Ali Haggar a déposé une nouvelle version (v3) du livrable « Conception » "
                        + "de votre projet.") && t.contains("après la date limite du jalon")));
    }

    @Test
    void annonceUnLivrableARevoirAvecLeCommentaire() {
        envoi.envoyer(new LivrableRelu("rt-001@insta.example", "Ali", "Hawa Ahmat", "Supervision d'un réseau",
                "Conception", 2, "conception.pdf", StatutRelecture.A_REVOIR, "Complétez le diagramme de classes."));
        verify(courriels).envoyer(eq("rt-001@insta.example"),
                eq("Livrable à revoir : Conception – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Ali") && t.contains("Hawa Ahmat demande de revoir la version 2 du "
                        + "livrable « Conception » de votre projet « Supervision d'un réseau ».")
                        && t.contains("Son commentaire :\nComplétez le diagramme de classes.")
                        && t.contains("nouvelle version corrigée") && t.contains("http://pfe.test/jalons")));
    }

    @Test
    void annonceUnLivrableValideSansCommentaire() {
        envoi.envoyer(new LivrableRelu("rt-002@insta.example", "Fatimé", "Hawa Ahmat", "Supervision d'un réseau",
                "Conception", 1, "conception.pdf", StatutRelecture.VALIDE, null));
        verify(courriels).envoyer(eq("rt-002@insta.example"),
                eq("Livrable validé : Conception – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Hawa Ahmat a validé la version 1 du livrable « Conception »")
                        && !t.contains("commentaire") && !t.contains("nouvelle version")));
    }
}
