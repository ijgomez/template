package org.myorganization.template.webapp.integration;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.ReportCategoryRepository;
import org.myorganization.template.core.repository.ReportRepository;
import org.myorganization.template.domain.entity.Profile2Report;
import org.myorganization.template.domain.entity.Report;
import org.myorganization.template.webapp.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test of the report definition endpoints and of the error mapping of report
 * execution, against the real security configuration, services and a PostgreSQL container.
 *
 * <p>Covers: permissions of GET/PUT/POST {@code /definition} (RNF-4.1), status codes and error
 * lists, sort whitelist (Property 3), converter errors as 400 (Property 5) and database errors
 * that must not leak SQL or driver text (Property 7).
 *
 * <p>Skipped explicitly when Docker is not available.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
class ReportDefinitionIntegrationTest {

    private static final long ADMIN_PROFILE_ID = 1000L;
    private static final long UNKNOWN_REPORT_ID = 999_999L;
    private static final String WRITE = "REPORT_DEFINITION_WRITE";

    /** Valid definition: required NUMBER filter, one sortable and one non sortable column. */
    private static final String VALID_DEFINITION = """
            {"schemaVersion":1,
             "filters":[{"name":"minId","label":"report.minId","type":"NUMBER","required":true}],
             "query":{"language":"SQL","dataSource":"default",
               "text":"SELECT u.username AS username, u.email AS email FROM template.users u WHERE u.id >= :minId"},
             "columns":[
               {"field":"username","label":"report.username","type":"STRING","sortable":true},
               {"field":"email","label":"report.email","type":"STRING","sortable":false}]}
            """;

    /** Valid per the validator, but fails when run: the table does not exist. */
    private static final String FAILING_DEFINITION = """
            {"schemaVersion":1,"filters":[],
             "query":{"language":"SQL","dataSource":"default",
               "text":"SELECT n.code AS code FROM template.no_such_table_zz n"},
             "columns":[{"field":"code","label":"report.code","type":"STRING","sortable":true}]}
            """;

    private static final String INVALID_DEFINITION = """
            {"schemaVersion":1,"filters":[],
             "query":{"language":"SQL","dataSource":"default","text":"DELETE FROM template.users"},
             "columns":[{"field":"code","label":"report.code","type":"STRING"}]}
            """;

    @Container
    @SuppressWarnings("resource") // closed by the Testcontainers extension via @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withInitScript("db/test-init-schema.sql")
            .withDatabaseName("template_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.liquibase.enabled", () -> "true");
        registry.add("spring.liquibase.change-log", () -> "classpath:db/changelog/db.changelog-test.xml");
        registry.add("spring.liquibase.contexts", () -> "test");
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

    private String token(String... authorities) {
        return "Bearer " + jwtTokenProvider.generateAccessToken("admin", "TestProfile", List.of(authorities));
    }

    // --- Permissions (RNF-4.1) ---

    @Test
    void definition_withoutWriteAction_returns403OnAllRoutes() throws Exception {
        Report report = createReport("RDE no write");
        String path = definitionPath(report.getId());
        String readExecute = token("REPORT_READ", "REPORT_EXECUTE");

        mockMvc.perform(get(path).header("Authorization", readExecute)).andExpect(status().isForbidden());
        mockMvc.perform(json(put(path), "{}").header("Authorization", readExecute)).andExpect(status().isForbidden());
        mockMvc.perform(json(post(path + "/test"), "{}").header("Authorization", readExecute))
                .andExpect(status().isForbidden());
    }

    @Test
    void definition_withoutAuthentication_isRejected() throws Exception {
        Report report = createReport("RDE anonymous");

        mockMvc.perform(get(definitionPath(report.getId())))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void definition_withWriteAction_allowsAllRoutes() throws Exception {
        Report report = createReport("RDE write");
        String path = definitionPath(report.getId());
        String writer = token(WRITE);

        mockMvc.perform(get(path).header("Authorization", writer)).andExpect(status().isNoContent());
        mockMvc.perform(json(put(path), VALID_DEFINITION).header("Authorization", writer))
                .andExpect(status().isOk());
        mockMvc.perform(json(post(path + "/test"), testBody(VALID_DEFINITION, "{\"minId\":\"0\"}"))
                        .header("Authorization", writer))
                .andExpect(status().isOk());
    }

    // --- GET / PUT / POST /test status codes ---

    @Test
    void get_returns204WithoutDefinitionAnd200AfterSaving() throws Exception {
        Report report = createReport("RDE get");
        String path = definitionPath(report.getId());

        mockMvc.perform(get(path).header("Authorization", token(WRITE))).andExpect(status().isNoContent());
        mockMvc.perform(json(put(path), VALID_DEFINITION).header("Authorization", token(WRITE)))
                .andExpect(status().isOk());
        mockMvc.perform(get(path).header("Authorization", token(WRITE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId").value(report.getId()))
                .andExpect(jsonPath("$.schemaVersion").value(1));
    }

    @Test
    void get_unknownReport_returns404() throws Exception {
        mockMvc.perform(get(definitionPath(UNKNOWN_REPORT_ID)).header("Authorization", token(WRITE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void put_unknownReport_returns404() throws Exception {
        mockMvc.perform(json(put(definitionPath(UNKNOWN_REPORT_ID)), VALID_DEFINITION)
                        .header("Authorization", token(WRITE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void put_invalidDefinition_returns400WithErrorsAndDoesNotSave() throws Exception {
        Report report = createReport("RDE put invalid");
        String path = definitionPath(report.getId());

        mockMvc.perform(json(put(path), INVALID_DEFINITION).header("Authorization", token(WRITE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors", hasSize(org.hamcrest.Matchers.greaterThan(0))));
        mockMvc.perform(get(path).header("Authorization", token(WRITE))).andExpect(status().isNoContent());
    }

    @Test
    void test_invalidDefinition_returns400WithErrors() throws Exception {
        Report report = createReport("RDE test invalid");

        mockMvc.perform(json(post(definitionPath(report.getId()) + "/test"),
                        testBody(INVALID_DEFINITION, "{}")).header("Authorization", token(WRITE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(org.hamcrest.Matchers.greaterThan(0))));
    }

    @Test
    void test_missingMandatoryFilter_returns400WithErrors() throws Exception {
        Report report = createReport("RDE test missing");

        mockMvc.perform(json(post(definitionPath(report.getId()) + "/test"),
                        testBody(VALID_DEFINITION, "{}")).header("Authorization", token(WRITE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("minId")));
    }

    @Test
    void test_validDefinition_returns200WithRows() throws Exception {
        Report report = createReport("RDE test ok");

        mockMvc.perform(json(post(definitionPath(report.getId()) + "/test"),
                        testBody(VALID_DEFINITION, "{\"minId\":\"0\"}")).header("Authorization", token(WRITE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].username").value(notNullValue()))
                .andExpect(jsonPath("$.columns", hasSize(2)));
    }

    // --- Execution errors (Properties 3, 5, 7) ---

    @Test
    void execute_sortByNonSortableColumn_returns400() throws Exception {
        Report report = savedAndAssigned("RDE sort non sortable", VALID_DEFINITION);

        mockMvc.perform(execute(report, "{\"minId\":\"0\"}").param("sort", "email,asc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void execute_sortByUnknownField_returns400() throws Exception {
        Report report = savedAndAssigned("RDE sort unknown", VALID_DEFINITION);

        mockMvc.perform(execute(report, "{\"minId\":\"0\"}").param("sort", "id;DROP TABLE users,asc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void execute_sortBySortableColumn_returns200() throws Exception {
        Report report = savedAndAssigned("RDE sort ok", VALID_DEFINITION);

        mockMvc.perform(execute(report, "{\"minId\":\"0\"}").param("sort", "username,desc"))
                .andExpect(status().isOk());
    }

    @Test
    void execute_missingMandatoryFilter_returns400() throws Exception {
        Report report = savedAndAssigned("RDE exec missing", VALID_DEFINITION);

        mockMvc.perform(execute(report, "{}")).andExpect(status().isBadRequest());
    }

    @Test
    void execute_unconvertibleFilterValue_returns400() throws Exception {
        Report report = savedAndAssigned("RDE exec invalid", VALID_DEFINITION);

        mockMvc.perform(execute(report, "{\"minId\":\"not-a-number\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void execute_databaseError_returns500WithoutSqlNorDriverMessage() throws Exception {
        Report report = savedAndAssigned("RDE exec db error", FAILING_DEFINITION);

        MvcResult result = mockMvc.perform(execute(report, "{}"))
                .andExpect(status().isInternalServerError())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContainIgnoringCase("no_such_table_zz")
                .doesNotContainIgnoringCase("select")
                .doesNotContainIgnoringCase("relation")
                .doesNotContainIgnoringCase("psql")
                .doesNotContainIgnoringCase("sqlstate")
                .doesNotContainIgnoringCase("ERROR:");
    }

    // --- helpers ---

    private static String definitionPath(Long reportId) {
        return "/api/v1/reports/" + reportId + "/definition";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
        return builder.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String testBody(String definition, String filterValues) {
        return "{\"definition\":" + definition + ",\"filterValues\":" + filterValues + "}";
    }

    private MockHttpServletRequestBuilder execute(Report report, String filters) {
        return json(post("/api/v1/reports/" + report.getId() + "/execute"), filters)
                .header("Authorization", token("REPORT_EXECUTE"))
                .param("page", "0")
                .param("size", "10");
    }

    private Report savedAndAssigned(String name, String definition) throws Exception {
        Report report = createReport(name);
        if (definition != null) {
            mockMvc.perform(json(put(definitionPath(report.getId())), definition)
                            .header("Authorization", token(WRITE)))
                    .andExpect(status().isOk());
        }
        profile2ReportRepository.save(new Profile2Report(
                profileRepository.getReferenceById(ADMIN_PROFILE_ID), report));
        return report;
    }

    private Report createReport(String name) {
        Report report = new Report();
        report.setCategory(reportCategoryRepository.findByName("General").orElseThrow());
        report.setName(name);
        report.setDescription("Report created by ReportDefinitionIntegrationTest");
        return reportRepository.save(report);
    }
}
