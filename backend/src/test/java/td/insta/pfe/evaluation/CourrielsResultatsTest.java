package td.insta.pfe.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import td.insta.pfe.courriel.CourrielService;
import td.insta.pfe.evaluation.EvenementsResultats.ResultatPublie;

/** US-52 : l'e-mail annonce la publication, sans la note ni une page qui n'existe pas encore (US-53). */
class CourrielsResultatsTest {

    private final CourrielService courriels = mock(CourrielService.class);

    @Test
    void annonceLaPublicationSansLaNote() {
        new CourrielsResultats(courriels).envoyer(new ResultatPublie("abdel.mahamat@insta.example", "Abdel", "RT",
                "Annuaire"));
        ArgumentCaptor<String> texte = ArgumentCaptor.forClass(String.class);
        verify(courriels).envoyer(eq("abdel.mahamat@insta.example"),
                eq("Résultat de votre soutenance publié – Plateforme PFE INSTA"), texte.capture());
        assertThat(texte.getValue()).isEqualTo("""
                Bonjour Abdel,

                Le résultat de la soutenance de votre projet « Annuaire » est publié. Pour connaître votre note, \
                adressez-vous au responsable de la filière RT.

                Pour des raisons de confidentialité, cet e-mail ne contient pas votre note.
                """).doesNotContain("http").doesNotContainPattern("\\d");
    }
}
