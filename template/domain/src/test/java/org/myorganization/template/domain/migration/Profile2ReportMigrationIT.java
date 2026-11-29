package org.myorganization.template.domain.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.changelog.ChangeSet;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

/**
 * Prueba de integración de la migración de {@code user2report} a {@code profile2report}
 * (changesets {@code 20261125}, {@code 20261126} y {@code 20261127}) sobre PostgreSQL 18.
 *
 * <p>Aplica el changelog maestro hasta el changeset anterior a la migración, siembra datos en
 * {@code user2report} (un usuario sin perfil y dos usuarios que comparten perfil con un informe
 * duplicado), ejecuta la migración y verifica {@code profile2report}, la eliminación de
 * {@code user2report} y la idempotencia de una segunda ejecución.
 *
 * <p><b>Validates: Requirements 2.2, 2.3, 2.4, 2.5, 2.7, 2.8, 10.8</b>
 */
@Testcontainers
class Profile2ReportMigrationIT {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.xml";
    private static final String FIRST_MIGRATION_CHANGESET = "20261125-create-profile2report-table";
    private static final String SCHEMA = "template";

    @Container
    @SuppressWarnings("resource") // cerrado por la extensión de Testcontainers vía @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18")
            .withInitScript("db/migration-init-schema.sql");

    @BeforeEach
    void resetDatabase() throws SQLException {
        try (Connection c = POSTGRES.createConnection(""); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
            s.execute("DROP TABLE IF EXISTS public.databasechangelog");
            s.execute("DROP TABLE IF EXISTS public.databasechangeloglock");
            s.execute("CREATE SCHEMA " + SCHEMA);
        }
    }

    @Test
    void migratesDeduplicatedProfileReportPairsAndDropsUser2Report() throws Exception {
        // given: esquema previo a la migración con datos en user2report
        updateUntilMigration();
        seedUser2Report();

        // when
        updateAll();

        // then
        try (Connection c = POSTGRES.createConnection("")) {
            assertThat(profile2report(c))
                    .as("pares (perfil, informe) deduplicados, sin el usuario sin perfil")
                    .containsExactly("1:10", "1:11", "1:12", "2:11");
            assertThat(tableExists(c, "user2report")).as("user2report eliminada").isFalse();
            assertThat(tableExists(c, "profile2report")).isTrue();
        }
    }

    @Test
    void secondExecutionDoesNotFailNorChangeData() throws Exception {
        // given
        updateUntilMigration();
        seedUser2Report();
        updateAll();
        List<String> afterFirstRun;
        try (Connection c = POSTGRES.createConnection("")) {
            afterFirstRun = profile2report(c);
            // fuerza la reevaluación de los changesets de la migración, como en un redespliegue
            try (Statement s = c.createStatement()) {
                s.execute("DELETE FROM public.databasechangelog WHERE id IN ("
                        + "'20261125-create-profile2report-table',"
                        + "'20261126-migrate-user2report-to-profile2report',"
                        + "'20261127-drop-user2report-table')");
            }
        }

        // when
        updateAll();

        // then
        try (Connection c = POSTGRES.createConnection("")) {
            assertThat(profile2report(c)).isEqualTo(afterFirstRun);
            assertThat(tableExists(c, "user2report")).isFalse();
            assertThat(count(c, "SELECT count(*) FROM public.databasechangelog WHERE exectype = 'MARK_RAN'"
                    + " AND id IN ('20261125-create-profile2report-table',"
                    + "'20261126-migrate-user2report-to-profile2report',"
                    + "'20261127-drop-user2report-table')")).isEqualTo(3);
        }
    }

    /** Aplica el changelog maestro hasta el changeset anterior a la migración (excluido). */
    private void updateUntilMigration() throws Exception {
        try (Liquibase liquibase = newLiquibase(POSTGRES.createConnection(""))) {
            List<ChangeSet> unrun = liquibase.listUnrunChangeSets(new Contexts(), new LabelExpression());
            List<String> ids = new ArrayList<>();
            unrun.forEach(cs -> ids.add(cs.getId()));
            int index = ids.indexOf(FIRST_MIGRATION_CHANGESET);
            assertThat(index).as("changeset %s en el changelog", FIRST_MIGRATION_CHANGESET).isPositive();
            liquibase.update(index, new Contexts(), new LabelExpression());
        }
    }

    private void updateAll() throws Exception {
        try (Liquibase liquibase = newLiquibase(POSTGRES.createConnection(""))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }

    private Liquibase newLiquibase(Connection connection) throws Exception {
        Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(connection));
        return new Liquibase(MASTER_CHANGELOG, new ClassLoaderResourceAccessor(), database);
    }

    /**
     * Perfiles 1 y 2; informes 10..13; usuarios 100 y 101 (perfil 1, comparten el informe 10),
     * 102 (perfil 2) y 103 (sin perfil, informe 13 que no debe migrarse).
     */
    private void seedUser2Report() throws SQLException {
        try (Connection c = POSTGRES.createConnection(""); Statement s = c.createStatement()) {
            // El esquema previo exige profile_fk NOT NULL; se relaja para reproducir datos heredados sin perfil.
            s.execute("ALTER TABLE template.users ALTER COLUMN profile_fk DROP NOT NULL");
            s.execute("INSERT INTO template.profile (id, name) VALUES (1, 'p1'), (2, 'p2')");
            s.execute("INSERT INTO template.report (id, name) VALUES (10, 'r10'), (11, 'r11'), (12, 'r12'), (13, 'r13')");
            s.execute("INSERT INTO template.users (id, username, password, first_name, last_name, email, profile_fk)"
                    + " VALUES (100, 'u100', 'x', 'a', 'a', 'a@a.es', 1),"
                    + " (101, 'u101', 'x', 'b', 'b', 'b@b.es', 1),"
                    + " (102, 'u102', 'x', 'c', 'c', 'c@c.es', 2),"
                    + " (103, 'u103', 'x', 'd', 'd', 'd@d.es', NULL)");
            s.execute("INSERT INTO template.user2report (user_fk, report_fk) VALUES"
                    + " (100, 10), (100, 11), (101, 10), (101, 12), (102, 11), (103, 13)");
        }
    }

    private List<String> profile2report(Connection c) throws SQLException {
        List<String> pairs = new ArrayList<>();
        try (Statement s = c.createStatement();
                ResultSet rs = s.executeQuery(
                        "SELECT profile_fk, report_fk FROM template.profile2report ORDER BY profile_fk, report_fk")) {
            while (rs.next()) {
                pairs.add(rs.getLong(1) + ":" + rs.getLong(2));
            }
        }
        return pairs;
    }

    private boolean tableExists(Connection c, String table) throws SQLException {
        return count(c, "SELECT count(*) FROM information_schema.tables"
                + " WHERE table_schema = 'template' AND table_name = '" + table + "'") == 1;
    }

    private int count(Connection c, String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
