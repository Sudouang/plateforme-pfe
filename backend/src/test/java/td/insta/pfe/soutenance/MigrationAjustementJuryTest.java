package td.insta.pfe.soutenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

/**
 * US-76, précision C : la migration V33 type les lignes de trace déjà écrites par l'US-44 comme des
 * déplacements, et la contrainte de type refuse une ligne incomplète. Base H2 isolée, sans Spring.
 */
class MigrationAjustementJuryTest {

    private static final String URL = "jdbc:h2:mem:migration_v33;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
            + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";

    @Test
    void lesLignesExistantesDeviennentDesDeplacementsEtLaContrainteRefuseUneLigneIncomplete() throws SQLException {
        migrer("32");
        try (Connection c = DriverManager.getConnection(URL, "sa", ""); Statement s = c.createStatement()) {
            s.execute("SET REFERENTIAL_INTEGRITY FALSE");
            s.execute("INSERT INTO ajustement_soutenance (planning_id, projet_id, ancien_creneau_id,"
                    + " ancienne_salle_id, nouveau_creneau_id, nouvelle_salle_id, auteur_id)"
                    + " VALUES (1, 1, 1, 1, 2, 2, 1)");
            s.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }

        migrer("33");

        try (Connection c = DriverManager.getConnection(URL, "sa", ""); Statement s = c.createStatement()) {
            try (ResultSet r = s.executeQuery("SELECT type, role, ancien_jure_id FROM ajustement_soutenance")) {
                assertThat(r.next()).isTrue();
                assertThat(r.getString("type")).isEqualTo("DEPLACEMENT");
                assertThat(r.getString("role")).isNull();
                assertThat(r.getObject("ancien_jure_id")).isNull();
                assertThat(r.next()).isFalse();
            }
            s.execute("SET REFERENTIAL_INTEGRITY FALSE");
            // Un remplacement sans membre entrant est refusé par la base.
            assertThatThrownBy(() -> s.execute("INSERT INTO ajustement_soutenance (planning_id, projet_id,"
                    + " auteur_id, type, role, ancien_jure_id) VALUES (1, 1, 1, 'REMPLACEMENT_JURE', 'PRESIDENT', 1)"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("ck_ajustement_type");
            s.execute("DROP ALL OBJECTS");
        }
    }

    private static void migrer(String version) {
        Flyway.configure().dataSource(URL, "sa", "")
                .locations("classpath:db/migration", "classpath:db/specifique/h2")
                .target(version).load().migrate();
    }
}
