package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class MotsAffichesTest {

    @Test
    void lesMotsCommunsRetrouventLeursAccents() {
        TexteSujet reference = new TexteSujet("sujet:1", "Économie d’électricité", "L'œuvre du réseau (2025).", null);
        assertThat(MotsAffiches.de(new Ressemblance(reference, 0.5,
                List.of("electricite", "oeuvre", "reseau", "economie", "absent"))))
                .containsExactly("électricité", "œuvre", "réseau", "économie", "absent");
    }
}
