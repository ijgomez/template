package org.myorganization.template.webapp.integration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that the example CXF web services are registered in {@code interface} on startup
 * and that every invocation is recorded in {@code interface_log}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class WebServicesInterfaceLogIntegrationTest {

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

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void should_registerSoapAndRestInterfaces_when_applicationStarted() {
        // when
        List<String> names = jdbcTemplate.queryForList(
                "SELECT name FROM interface WHERE name IN ('SOAP Greeting', 'REST Greeting')", String.class);

        // then
        assertThat(names).containsExactlyInAnyOrder("SOAP Greeting", "REST Greeting");
    }

    @Test
    void should_logInvocation_when_restGreetingCalled() throws Exception {
        // given
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/template/services/rest/greeting/Ana"))
                .header("Accept", "application/json").GET().build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        Map<String, Object> log = lastLog("REST Greeting");
        assertThat(log.get("operation_type")).isEqualTo("GET");
        assertThat(log.get("status")).isEqualTo("SUCCESS");
        assertThat((String) log.get("request_payload")).contains("Ana");
        assertThat((String) log.get("response_payload")).contains("Hello, Ana!");
    }

    @Test
    void should_logInvocation_when_soapGreetingCalled() throws Exception {
        // given
        String envelope = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " xmlns:ex=\"http://template.myorganization.org/ws/example\"><soapenv:Body>"
                + "<ex:greet><name>Luis</name></ex:greet></soapenv:Body></soapenv:Envelope>";
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/template/services/soap/greeting"))
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(envelope)).build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        Map<String, Object> log = lastLog("SOAP Greeting");
        assertThat(log.get("operation_type")).isEqualTo("POST");
        assertThat(log.get("status")).isEqualTo("SUCCESS");
        assertThat((String) log.get("request_payload")).contains("Luis");
        assertThat((String) log.get("response_payload")).contains("Hello, Luis!");
    }

    @Test
    void should_logError_when_soapRequestFails() throws Exception {
        // given
        String envelope = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " xmlns:ex=\"http://template.myorganization.org/ws/example\"><soapenv:Body>"
                + "<ex:unknownOperation/></soapenv:Body></soapenv:Envelope>";
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/template/services/soap/greeting"))
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(envelope)).build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.statusCode()).isEqualTo(500);
        Map<String, Object> log = lastLog("SOAP Greeting");
        assertThat(log.get("status")).isEqualTo("ERROR");
        assertThat((String) log.get("response_payload")).isNotBlank();
    }

    private Map<String, Object> lastLog(String interfaceName) {
        return jdbcTemplate.queryForMap(
                "SELECT operation_type, status, request_payload, response_payload FROM interface_log"
                        + " WHERE interface_name = ? ORDER BY id DESC LIMIT 1", interfaceName);
    }
}
