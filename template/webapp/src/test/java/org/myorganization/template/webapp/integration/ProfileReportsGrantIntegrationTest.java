package org.myorganization.template.webapp.integration;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.myorganization.template.core.repository.Profile2ReportRepository;
import org.myorganization.template.core.repository.ProfileRepository;
import org.myorganization.template.core.repository.ReportCategoryRepository;
import org.myorganization.template.core.repository.ReportRepository;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test for the segregation-of-duties guard (SEC-07) applied to the
 * report associations of a profile ({@code reportIds}).
 *
 * <p>
 * Changing the set of reports of a profile requires {@code PROFILE_GRANT} in
 * addition to {@code PROFILE_WRITE}. A rejected request (403) must leave the
 * previous associations untouched, while editing other fields with an unchanged
 * set of reports does not require the grant authority.
 * </p>
 *
 * <p>
 * Uses a real PostgreSQL database via Testcontainers.
 * </p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class ProfileReportsGrantIntegrationTest {

    private static final String PROFILES_URL = "/api/v1/administration/security/profiles";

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
    private ProfileRepository profileRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private ReportCategoryRepository reportCategoryRepository;

    @Autowired
    private Profile2ReportRepository profile2ReportRepository;

    private String token(String... authorities) {
        return jwtTokenProvider.generateAccessToken("secuser", "TestProfile", List.of(authorities));
    }

    @Test
    void postProfile_withReportsAndOnlyProfileWrite_returns403() throws Exception {
        Report report = createReport();
        String name = uniqueName("CreateDenied");

        mockMvc.perform(post(PROFILES_URL)
                .header("Authorization", "Bearer " + token("PROFILE_WRITE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(name, report.getId())))
                .andExpect(status().isForbidden());
    }

    @Test
    void putProfile_addingReportWithOnlyProfileWrite_returns403AndKeepsAssociations() throws Exception {
        // given
        Report first = createReport();
        Report second = createReport();
        long profileId = createProfileWithReports(first.getId());

        // when / then
        mockMvc.perform(put(PROFILES_URL + "/" + profileId)
                .header("Authorization", "Bearer " + token("PROFILE_WRITE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(nameOf(profileId), first.getId(), second.getId())))
                .andExpect(status().isForbidden());


        // then: previous state
        assertThat(reportIdsOf(profileId)).isEqualTo(Set.of(first.getId()));
    }

    @Test
    void putProfile_removingAllReportsWithOnlyProfileWrite_returns403AndKeepsAssociations() throws Exception {
        // given
        Report first = createReport();
        Report second = createReport();
        long profileId = createProfileWithReports(first.getId(), second.getId());

        // when / then
        mockMvc.perform(put(PROFILES_URL + "/" + profileId)
                .header("Authorization", "Bearer " + token("PROFILE_WRITE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(nameOf(profileId))))
                .andExpect(status().isForbidden());


        // then: previous state
        assertThat(reportIdsOf(profileId)).isEqualTo(Set.of(first.getId(), second.getId()));
    }

    @Test
    void putProfile_changingReportsWithProfileGrant_returns200AndReplacesAssociations() throws Exception {
        // given
        Report first = createReport();
        Report second = createReport();
        long profileId = createProfileWithReports(first.getId());

        // when / then
        mockMvc.perform(put(PROFILES_URL + "/" + profileId)
                .header("Authorization", "Bearer " + token("PROFILE_WRITE", "PROFILE_GRANT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(nameOf(profileId), second.getId())))
                .andExpect(status().isOk());


        // then: previous state
        assertThat(reportIdsOf(profileId)).isEqualTo(Set.of(second.getId()));
    }

    @Test
    void putProfile_sameReportsWithOnlyProfileWrite_returns200AndKeepsAssociations() throws Exception {
        Report first = createReport();
        long profileId = createProfileWithReports(first.getId());

        // when / then
        mockMvc.perform(put(PROFILES_URL + "/" + profileId)
                .header("Authorization", "Bearer " + token("PROFILE_WRITE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(uniqueName("Renamed"), first.getId())))
                .andExpect(status().isOk());


        // then: previous state
        assertThat(reportIdsOf(profileId)).isEqualTo(Set.of(first.getId()));
    }

    // --- helpers ---

    private Report createReport() {
        Report report = new Report();
        report.setCategory(reportCategoryRepository.findByName("General").orElseThrow());
        report.setName(uniqueName("Report"));
        report.setDescription("Report created by ProfileReportsGrantIntegrationTest");
        return reportRepository.save(report);
    }

    /** Creates a profile with the given reports through the API, holding the grant. */
    private long createProfileWithReports(Long... reportIds) throws Exception {
        String name = uniqueName("Profile");
        mockMvc.perform(post(PROFILES_URL)
                .header("Authorization", "Bearer " + token("PROFILE_WRITE", "PROFILE_GRANT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(name, reportIds)))
                .andExpect(status().isCreated());
        return profileRepository.findByName(name).orElseThrow().getId();
    }

    private String nameOf(long profileId) {
        return profileRepository.findById(profileId).orElseThrow().getName();
    }

    private Set<Long> reportIdsOf(long profileId) {
        return profile2ReportRepository.findByIdProfileId(profileId).stream()
                .map(p2r -> p2r.getId().getReportId())
                .collect(Collectors.toSet());
    }

    private static String body(String name, Long... reportIds) {
        String ids = List.of(reportIds).stream().map(String::valueOf).collect(Collectors.joining(","));
        return "{\"name\":\"" + name + "\",\"description\":\"desc\",\"actionIds\":[],\"reportIds\":[" + ids + "]}";
    }

    private static String uniqueName(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
