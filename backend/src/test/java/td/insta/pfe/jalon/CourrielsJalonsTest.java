package td.insta.pfe.jalon;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.jalon.EvenementsJalons.Changement;
import td.insta.pfe.jalon.EvenementsJalons.LigneCalendrier;

/** US-26 : étudiants et encadrants reçoivent le calendrier des jalons, avec ce qui a changé. */
class CourrielsJalonsTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsJalons envoi = new CourrielsJalons(courriels, "http://pfe.test/");

    private static final List<LigneCalendrier> CALENDRIER = List.of(
            new LigneCalendrier("Cahier des charges", LocalDate.of(2026, 1, 15), null),
            new LigneCalendrier("Conception", LocalDate.of(2026, 3, 2), Changement.MODIFIE),
            new LigneCalendrier("Rapport final", LocalDate.of(2026, 6, 30), Changement.NOUVEAU));

    @Test
    void annonceLesPremiersJalonsALEtudiant() {
        envoi.envoyer(new AvisJalons("a.haggar@insta.example", "Ali", false, "RT", "2025-2026", true, CALENDRIER,
                List.of()));
        verify(courriels).envoyerSecondaire(eq("a.haggar@insta.example"),
                eq("Jalons de l'année 2025-2026 – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Ali") && t.contains("a fixé les jalons de votre PFE")
                        && t.contains("- 15 janvier 2026 : Cahier des charges\n- 2 mars 2026 : Conception\n")
                        && !t.contains("(nouveau)") && !t.contains("retiré") && t.contains("http://pfe.test/jalons")));
    }

    @Test
    void signaleLesChangementsALEncadrant() {
        envoi.envoyer(new AvisJalons("h.ahmat@insta.example", "Hawa", true, "RT", "2025-2026", false, CALENDRIER,
                List.of("Rapport intermédiaire", "Soutenance blanche")));
        verify(courriels).envoyerSecondaire(eq("h.ahmat@insta.example"),
                eq("Jalons de l'année 2025-2026 modifiés – Plateforme PFE INSTA"),
                argThat(t -> t.contains("a modifié les jalons des projets de RT que vous encadrez")
                        && t.contains("- 15 janvier 2026 : Cahier des charges\n")
                        && t.contains("- 2 mars 2026 : Conception (modifié)")
                        && t.contains("- 30 juin 2026 : Rapport final (nouveau)")
                        && t.contains("Jalons retirés : « Rapport intermédiaire », « Soutenance blanche ».")));
    }

    @Test
    void annonceUnCalendrierVide() {
        envoi.envoyer(new AvisJalons("a.haggar@insta.example", "Ali", false, "RT", "2025-2026", false, List.of(),
                List.of("Conception")));
        verify(courriels).envoyerSecondaire(eq("a.haggar@insta.example"),
                argThat(o -> o.endsWith("modifiés – Plateforme PFE INSTA")),
                argThat(t -> t.contains("(aucun jalon pour le moment)") && t.contains("Jalon retiré : « Conception ».")));
    }
}
