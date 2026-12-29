package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;

/** US-52 : l'e-mail annonce la publication, sans la note, avec le lien vers la page où la lire (US-53). */
class CourrielsResultatsTest {

    private final CourrielService courriels = mock(CourrielService.class);

    @Test
    void annonceLaPublicationSansLaNote() {
        new CourrielsResultats(courriels, "http://pfe.test/").envoyer(new ResultatPublie(
                "abdel.mahamat@insta.example", "Abdel", "Annuaire"));
        ArgumentCaptor<String> texte = ArgumentCaptor.forClass(String.class);
        verify(courriels).envoyer(eq("abdel.mahamat@insta.example"),
                eq("Résultat de votre soutenance publié – Plateforme PFE INSTA"), texte.capture());
        assertThat(texte.getValue()).isEqualTo("""
                Bonjour Abdel,

                Le résultat de la soutenance de votre projet « Annuaire » est publié. Consultez-le dans la \
                plateforme, page « Mes soutenances ».

                http://pfe.test/soutenances/mes-soutenances

                Pour des raisons de confidentialité, cet e-mail ne contient pas votre note.
                """).doesNotContainPattern("\\d");
    }
}
