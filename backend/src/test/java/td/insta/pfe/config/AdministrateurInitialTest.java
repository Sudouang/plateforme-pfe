package td.insta.pfe.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.UtilisateurRepository;

@SpringBootTest
@Transactional
class AdministrateurInitialTest {

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private PasswordEncoder encodeur;

    @Test
    void creeLAdministrateurQuandIlNEnExisteAucun() {
        new AdministrateurInitial(utilisateurs, encodeur, "Chef@INSTA.td", "un-mot-de-passe-solide")
                .run(null);

        assertThat(utilisateurs.findByEmail("chef@insta.td"))
                .hasValueSatisfying(u -> {
                    assertThat(u.getRole()).isEqualTo(Role.ADMINISTRATEUR);
                    assertThat(encodeur.matches("un-mot-de-passe-solide", u.getMotDePasse())).isTrue();
                });
    }

    @Test
    void neCreeRienSansVariables() {
        new AdministrateurInitial(utilisateurs, encodeur, "", "").run(null);
        assertThat(utilisateurs.existsByRole(Role.ADMINISTRATEUR)).isFalse();
    }

    @Test
    void refuseUnMotDePasseTropCourt() {
        new AdministrateurInitial(utilisateurs, encodeur, "chef@insta.td", "court").run(null);
        assertThat(utilisateurs.findByEmail("chef@insta.td")).isEmpty();
    }

    @Test
    void neCreePasDeSecondAdministrateur() {
        new AdministrateurInitial(utilisateurs, encodeur, "premier@insta.td", "un-mot-de-passe-solide").run(null);
        new AdministrateurInitial(utilisateurs, encodeur, "second@insta.td", "un-mot-de-passe-solide").run(null);
        assertThat(utilisateurs.findByEmail("second@insta.td")).isEmpty();
    }
}
