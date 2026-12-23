package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * La base elle-même refuse deux salles dont les noms ne diffèrent que par les majuscules
 * (V25_1, US-39), même sans passer par le service qui le vérifie déjà.
 */
@SpringBootTest
@Transactional
class SalleNomUniqueTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void laBaseRefuseUnNomDejaPrisAuxMajusculesPres() {
        jdbc.update("insert into salle (nom, capacite) values ('Salle A', 30)");
        assertThatThrownBy(() -> jdbc.update("insert into salle (nom, capacite) values ('salle a', 20)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
