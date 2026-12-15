package td.insta.pfe.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CourrielsMotDePasseTest {

    @Test
    void retireLesBarresFinalesDeLAdressePublique() {
        assertThat(CourrielsMotDePasse.sansBarresFinales("http://pfe.insta.td")).isEqualTo("http://pfe.insta.td");
        assertThat(CourrielsMotDePasse.sansBarresFinales("http://pfe.insta.td/")).isEqualTo("http://pfe.insta.td");
        assertThat(CourrielsMotDePasse.sansBarresFinales("http://pfe.insta.td///")).isEqualTo("http://pfe.insta.td");
        assertThat(CourrielsMotDePasse.sansBarresFinales("/")).isEmpty();
        assertThat(CourrielsMotDePasse.sansBarresFinales("")).isEmpty();
    }
}
