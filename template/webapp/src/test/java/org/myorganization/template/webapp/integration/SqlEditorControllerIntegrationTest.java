package org.myorganization.template.webapp.integration;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.myorganization.template.core.service.SqlEditorHistoryService;
import org.myorganization.template.core.service.SqlEditorService;
import org.myorganization.template.domain.dto.SqlExecutionResponseDTO;
import org.myorganization.template.domain.dto.SqlHistoryDTO;
import org.myorganization.template.domain.enums.SqlExecutionStatus;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.myorganization.template.webapp.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc tests for {@code SqlEditorControllerImpl} against the real {@code SecurityConfig} and
 * {@code GlobalExceptionHandler}. The core services are mocked; the database is only needed to
 * boot the application context.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class SqlEditorControllerIntegrationTest {

    private static final String BASE = "/api/v1/administration/sql-editor";
    private static final String ACTION = "SQL_EDITOR_EXECUTE";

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

    @MockitoBean
    private SqlEditorService sqlEditorService;

    @MockitoBean
    private SqlEditorHistoryService sqlEditorHistoryService;

    @BeforeEach
    void resetMocks() {
        reset(sqlEditorService, sqlEditorHistoryService);
    }

    private String token(String username, String... authorities) {
        return jwtTokenProvider.generateAccessToken(username, "TestProfile", List.of(authorities));
    }

    private static String body(String sql) {
        return "{\"sql\":\"" + sql + "\"}";
    }

    // ---- POST /execute ----

    @Test
    void execute_withAction_returns200AndUsesAuthenticatedUser() throws Exception {
        when(sqlEditorService.execute(anyString(), anyString()))
                .thenReturn(new SqlExecutionResponseDTO(SqlExecutionStatus.SUCCESS, 5L, List.of(), null));

        mockMvc.perform(post(BASE + "/execute")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("SELECT 1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        verify(sqlEditorService).execute("SELECT 1", "sqluser");
    }

    @Test
    void execute_blankSql_returns400WithoutCallingService() throws Exception {
        mockMvc.perform(post(BASE + "/execute")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("   ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.trace").doesNotExist());

        verifyNoInteractions(sqlEditorService);
    }

    @Test
    void execute_tooLongSql_returns400WithoutCallingService() throws Exception {
        mockMvc.perform(post(BASE + "/execute")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("a".repeat(100_001))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sqlEditorService);
    }

    @Test
    void execute_rejectedScript_returns400WithoutTrace() throws Exception {
        when(sqlEditorService.execute(anyString(), anyString()))
                .thenThrow(new ValidationException("Statement 1 is not allowed"));

        mockMvc.perform(post(BASE + "/execute")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("DROP TABLE users")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("ValidationException"))))
                .andExpect(content().string(not(containsString("org.myorganization"))))
                .andExpect(content().string(not(containsString("\tat "))));
    }

    @Test
    void execute_withoutToken_returns401() throws Exception {
        mockMvc.perform(post(BASE + "/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("SELECT 1")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sqlEditorService);
    }

    @Test
    void execute_withoutAction_returns403() throws Exception {
        mockMvc.perform(post(BASE + "/execute")
                        .header("Authorization", "Bearer " + token("sqluser", "ACTION_READ"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("SELECT 1")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sqlEditorService);
    }

    // ---- GET /history ----

    @Test
    void history_withAction_returns200OnlyForAuthenticatedUser() throws Exception {
        SqlHistoryDTO dto = new SqlHistoryDTO(1L, "SELECT 1", SqlExecutionStatus.SUCCESS, 3L,
                OffsetDateTime.now(ZoneOffset.UTC));
        when(sqlEditorHistoryService.findByUser(anyString(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(dto)));

        mockMvc.perform(get(BASE + "/history")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(sqlEditorHistoryService).findByUser(eq("sqluser"), pageable.capture());
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt")).isNotNull();
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt").isDescending()).isTrue();
    }

    @Test
    void history_allowedSort_returns200() throws Exception {
        when(sqlEditorHistoryService.findByUser(anyString(), any(Pageable.class)))
                .thenReturn((Page<SqlHistoryDTO>) new PageImpl<SqlHistoryDTO>(List.of()));

        mockMvc.perform(get(BASE + "/history").param("sort", "durationMs,asc")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION)))
                .andExpect(status().isOk());
    }

    @Test
    void history_disallowedSort_returns400WithoutTrace() throws Exception {
        mockMvc.perform(get(BASE + "/history").param("sort", "sqlText,asc")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("org.springframework"))));

        verify(sqlEditorHistoryService, never()).findByUser(anyString(), any(Pageable.class));
    }

    @Test
    void history_withoutToken_returns401() throws Exception {
        mockMvc.perform(get(BASE + "/history")).andExpect(status().isUnauthorized());
    }

    @Test
    void history_withoutAction_returns403() throws Exception {
        mockMvc.perform(get(BASE + "/history")
                        .header("Authorization", "Bearer " + token("sqluser", "ACTION_READ")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sqlEditorHistoryService);
    }

    // ---- DELETE /history/{id} ----

    @Test
    void deleteHistory_ownEntry_returns204() throws Exception {
        mockMvc.perform(delete(BASE + "/history/7")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION)))
                .andExpect(status().isNoContent());

        verify(sqlEditorHistoryService).deleteOwn(7L, "sqluser");
    }

    @Test
    void deleteHistory_foreignEntry_returns404WithoutTrace() throws Exception {
        doThrow(new EntityNotFoundException("SqlHistory", 7L))
                .when(sqlEditorHistoryService).deleteOwn(7L, "sqluser");

        mockMvc.perform(delete(BASE + "/history/7")
                        .header("Authorization", "Bearer " + token("sqluser", ACTION)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("EntityNotFoundException"))))
                .andExpect(content().string(not(containsString("org.myorganization"))));
    }

    @Test
    void deleteHistory_withoutToken_returns401() throws Exception {
        mockMvc.perform(delete(BASE + "/history/7")).andExpect(status().isUnauthorized());
    }

    @Test
    void deleteHistory_withoutAction_returns403() throws Exception {
        mockMvc.perform(delete(BASE + "/history/7")
                        .header("Authorization", "Bearer " + token("sqluser", "ACTION_READ")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sqlEditorHistoryService);
    }
}
