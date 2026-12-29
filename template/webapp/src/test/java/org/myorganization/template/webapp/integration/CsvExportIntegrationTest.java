package org.myorganization.template.webapp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.myorganization.template.webapp.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration test of the server-side CSV exports against the real Spring Security
 * configuration: every export requires the same authority as its list, is generated as UTF-8
 * with BOM, and uses the language requested by the user for the headers.
 *
 * <p>Uses a real PostgreSQL database via Testcontainers and the seeded admin user.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class CsvExportIntegrationTest {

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

    private String token(String... authorities) {
        return "Bearer " + jwtTokenProvider.generateAccessToken("admin", "TestProfile", List.of(authorities));
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/administration/security/users/export, USER_READ",
            "/api/v1/administration/security/profiles/export, PROFILE_READ",
            "/api/v1/administration/security/actions/export, ACTION_READ",
            "/api/v1/administration/parameters/export, SYSTEM_PARAMETER_READ",
            "/api/v1/administration/audit/export, SYSTEM_LOG_READ",
            "/api/v1/interfaces/monitor/export, INTERFACES_READ",
            "/api/v1/interfaces/configuration/export, INTERFACES_READ",
            "/api/v1/administration/cluster/blocks/export, CLUSTER_LOCK_READ",
            "/api/v1/administration/cluster/nodes/export, CLUSTER_NODE_READ"
    })
    void export_requiresTheAuthorityOfTheList_andReturnsUtf8CsvWithBom(String path, String authority)
            throws Exception {
        mockMvc.perform(get(path).header("Authorization", token("REPORT_READ")))
                .andExpect(status().isForbidden());

        MvcResult result = mockMvc.perform(get(path)
                        .header("Authorization", token(authority))
                        .param("lang", "es")
                        .param("timeZone", "Europe/Madrid"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getContentType()).isEqualTo("text/csv;charset=UTF-8");
        assertThat(result.getResponse().getHeader("Content-Disposition")).contains("attachment").contains(".csv");
        byte[] body = result.getResponse().getContentAsByteArray();
        assertThat(body).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
    }

    @Test
    void exportUsers_usesTheRequestedLanguageForHeaders_andListsTheSeededAdmin() throws Exception {
        String es = mockMvc.perform(get("/api/v1/administration/security/users/export")
                        .header("Authorization", token("USER_READ"))
                        .param("lang", "es")
                        .param("timeZone", "Europe/Madrid"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String en = mockMvc.perform(get("/api/v1/administration/security/users/export")
                        .header("Authorization", token("USER_READ"))
                        .param("lang", "en"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(es).startsWith("\uFEFFUsuario,Nombre,Apellidos,Email,Perfil,Bloqueada,\u00DAltimo acceso\r\n");
        assertThat(en).startsWith("\uFEFFUsername,First Name,Last Name,Email,Profile,Locked,Last Access\r\n");
        assertThat(es).contains("admin");
    }

    @Test
    void export_rejectsASortFieldThatIsNotAllowed() throws Exception {
        mockMvc.perform(get("/api/v1/administration/security/users/export")
                        .header("Authorization", token("USER_READ"))
                        .param("sort", "password,asc"))
                .andExpect(status().isBadRequest());
    }
}
