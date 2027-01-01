package org.myorganization.template.webapp.integration;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.ReportCategoryRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.core.service.ReportDataSourceRegistry;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.webapp.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test of the read-only report datasource (RNF-1.2) against PostgreSQL.
 *
 * <p>A database role with only {@code SELECT} on one table backs the {@code default} report
 * datasource. A real definition runs through the REST API (result, pagination, order) and an
 * {@code UPDATE} through that datasource is rejected, both by the read-only connection and, with
 * a writable connection, by the missing privilege.
 *
 * <p>Skipped explicitly when Docker is not available.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
class ReportReadOnlyDatasourceIntegrationTest {

    private static final String RO_USER = "report_ro";
    private static final String RO_PASSWORD = "report_ro_pw";
    private static final long ADMIN_PROFILE_ID = 1000L;
    private static final int ROWS = 25;

    private static final String DEFINITION = """
            {"schemaVersion":1,"filters":[],
             "query":{"language":"SQL","dataSource":"default",
               "text":"SELECT s.id AS id, s.name AS name, s.amount AS amount FROM template.report_ro_sample s"},
             "columns":[
               {"field":"id","label":"report.id","type":"NUMBER","sortable":true},
               {"field":"name","label":"report.name","type":"STRING","sortable":true},
               {"field":"amount","label":"report.amount","type":"NUMBER","sortable":true}]}
            """;

    @Container
    @SuppressWarnings("resource") // closed by the Testcontainers extension via @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withInitScript("db/test-init-schema.sql")
            .withDatabaseName("template_test")
            .withUsername("test")
            .withPassword("test");

    /** Creates the sample table and a role that can only read it (runs before the Spring context). */
    @BeforeAll
    static void createReadOnlyRole() throws SQLException {
        try (Connection admin = DriverManager.getConnection(postgres.getJdbcUrl(), "test", "test");
                Statement st = admin.createStatement()) {
            st.execute("CREATE TABLE template.report_ro_sample (id integer PRIMARY KEY, name varchar(50) NOT NULL,"
                    + " amount integer NOT NULL)");
            st.execute("INSERT INTO template.report_ro_sample SELECT g, 'name-' || g, g * 10 FROM generate_series(1, "
                    + ROWS + ") g");
            st.execute("CREATE ROLE " + RO_USER + " LOGIN PASSWORD '" + RO_PASSWORD + "'");
            st.execute("GRANT USAGE ON SCHEMA template TO " + RO_USER);
            st.execute("GRANT SELECT ON template.report_ro_sample TO " + RO_USER);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.liquibase.enabled", () -> "true");
        registry.add("spring.liquibase.change-log", () -> "classpath:db/changelog/db.changelog-test.xml");
        registry.add("spring.liquibase.contexts", () -> "test");
        // Report datasource 'default' with the SELECT-only role.
        registry.add("template.reports.datasources.default.url", postgres::getJdbcUrl);
        registry.add("template.reports.datasources.default.username", () -> RO_USER);
        registry.add("template.reports.datasources.default.password", () -> RO_PASSWORD);
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenProvider jwtTokenProvider;
    @Autowired
    private ReportRepository reportRepository;
    @Autowired
    private ReportCategoryRepository reportCategoryRepository;
    @Autowired
    private Profile2ReportRepository profile2ReportRepository;
    @Autowired
    private ProfileRepository profileRepository;
    @Autowired
    private ReportDataSourceRegistry registry;

    private String token(String... authorities) {
        return "Bearer " + jwtTokenProvider.generateAccessToken("admin", "TestProfile", List.of(authorities));
    }

    @Test
    void execute_withSelectOnlyRole_returnsPaginatedSortedRows() throws Exception {
        Report report = createAssignedReportWithDefinition("RO paging");

        // Page 0, ordered by amount descending: the largest amount comes first.
        mockMvc.perform(execute(report, 0, 10, "amount,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(ROWS))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.rows", hasSize(10)))
                .andExpect(jsonPath("$.rows[0].amount").value(ROWS * 10))
                .andExpect(jsonPath("$.rows[0].name").value("name-" + ROWS))
                .andExpect(jsonPath("$.rows[9].amount").value((ROWS - 9) * 10));

        // Last page holds the remaining rows, ordered ascending this time.
        mockMvc.perform(execute(report, 2, 10, "id,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(2))
                .andExpect(jsonPath("$.rows", hasSize(5)))
                .andExpect(jsonPath("$.rows[0].id").value(21))
                .andExpect(jsonPath("$.rows[4].id").value(25));
    }

    @Test
    void update_throughReportDatasource_isRejectedAndDataIsUnchanged() {
        NamedParameterJdbcTemplate template = registry.getTemplate(ReportDataSourceRegistry.DEFAULT);
        Map<String, Object> noParams = Map.of();

        assertThatThrownBy(() -> template.update("UPDATE template.report_ro_sample SET amount = 0", noParams))
                .isInstanceOf(DataAccessException.class);

        Integer zeroes = registry.getTemplate(ReportDataSourceRegistry.DEFAULT).queryForObject(
                "SELECT COUNT(*) FROM template.report_ro_sample WHERE amount = 0", Map.of(), Integer.class);
        assertThat(zeroes).isZero();
    }

    @Test
    void update_withWritableConnectionOfTheRole_isDeniedByPrivileges() throws SQLException {
        try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), RO_USER, RO_PASSWORD);
                Statement st = connection.createStatement()) {
            connection.setReadOnly(false);
            assertThat(st.executeQuery("SELECT COUNT(*) FROM template.report_ro_sample").next()).isTrue();

            assertThatThrownBy(() -> st.executeUpdate("UPDATE template.report_ro_sample SET amount = 0"))
                    .isInstanceOfSatisfying(SQLException.class,
                            e -> assertThat(e.getSQLState()).isEqualTo("42501")); // insufficient_privilege
            assertThatThrownBy(() -> st.executeUpdate("DELETE FROM template.report_ro_sample"))
                    .isInstanceOfSatisfying(SQLException.class,
                            e -> assertThat(e.getSQLState()).isEqualTo("42501"));
            assertThatThrownBy(() -> st.executeQuery("SELECT * FROM template.users"))
                    .isInstanceOfSatisfying(SQLException.class,
                            e -> assertThat(e.getSQLState()).isEqualTo("42501"));
        }
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder execute(
            Report report, int page, int size, String sort) {
        return post("/api/v1/reports/" + report.getId() + "/execute")
                .header("Authorization", token("REPORT_EXECUTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .param("page", String.valueOf(page))
                .param("size", String.valueOf(size))
                .param("sort", sort);
    }

    private Report createAssignedReportWithDefinition(String name) throws Exception {
        Report report = new Report();
        report.setCategory(reportCategoryRepository.findByName("General").orElseThrow());
        report.setName(name);
        report.setDescription("Report created by ReportReadOnlyDatasourceIntegrationTest");
        report = reportRepository.save(report);
        mockMvc.perform(put("/api/v1/reports/" + report.getId() + "/definition")
                        .header("Authorization", token("REPORT_DEFINITION_WRITE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DEFINITION))
                .andExpect(status().isOk());
        profile2ReportRepository.save(new Profile2Report(
                profileRepository.getReferenceById(ADMIN_PROFILE_ID), report));
        return report;
    }
}
