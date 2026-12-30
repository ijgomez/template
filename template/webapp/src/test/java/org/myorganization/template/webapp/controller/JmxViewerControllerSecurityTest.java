package org.myorganization.template.webapp.controller;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.myorganization.template.core.service.jmx.JmxViewerService;
import org.myorganization.template.domain.dto.JmxDomainDTO;
import org.myorganization.template.domain.exception.EntityNotFoundException;
import org.myorganization.template.domain.exception.ValidationException;
import org.myorganization.template.webapp.exceptions.GlobalExceptionHandler;
import org.myorganization.template.webapp.security.JwtAuthenticationFilter;
import org.myorganization.template.webapp.security.JwtTokenProvider;
import org.myorganization.template.webapp.security.SecurityConfig;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import jakarta.servlet.Filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests of {@link JmxViewerControllerImpl} through the real {@link SecurityConfig} filter chain:
 * 200, 400, 404, 401, 403 and 405 (POST, PUT, PATCH, DELETE), and error bodies without stack traces.
 * <p>
 * <b>Validates: Requirements 2.1, 2.2, 2.3, 2.4, 4.6, 4.7</b>
 */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = JmxViewerControllerSecurityTest.TestConfig.class)
class JmxViewerControllerSecurityTest {

    private static final String BASE = "/api/v1/administration/jmx";
    private static final String DOMAINS = BASE + "/domains";
    private static final String MBEAN = BASE + "/mbean";
    private static final String SECRET = "test-secret-key-for-jmx-viewer-security-minimum-32-chars";

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, GlobalExceptionHandler.class})
    static class TestConfig {

        @Bean
        JwtTokenProvider jwtTokenProvider() {
            return new JwtTokenProvider(SECRET, 900000L);
        }

        @Bean
        UserDetailsService userDetailsService() {
            return new InMemoryUserDetailsManager();
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenProvider provider) {
            return new JwtAuthenticationFilter(provider);
        }

        @Bean
        JmxViewerService jmxViewerService() {
            return Mockito.mock(JmxViewerService.class);
        }

        @Bean
        JmxViewerControllerImpl jmxViewerControllerImpl(JmxViewerService service) {
            return new JmxViewerControllerImpl(service);
        }
    }

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private Filter springSecurityFilterChain;
    @Autowired
    private JwtTokenProvider tokenProvider;
    @Autowired
    private JmxViewerService jmxViewerService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(jmxViewerService);
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity(springSecurityFilterChain)).build();
    }

    private String bearer(String... actions) {
        return "Bearer " + tokenProvider.generateAccessToken("jmx-user", "Profile", List.of(actions));
    }

    @Test
    void should_return200_when_userHasJmxViewerRead() throws Exception {
        // given
        when(jmxViewerService.listDomains(eq("jmx-user"))).thenReturn(List.of(new JmxDomainDTO("java.lang", 22)));

        // when / then
        mockMvc.perform(MockMvcRequestBuilders.get(DOMAINS).header("Authorization", bearer("JMX_VIEWER_READ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("java.lang"));
    }

    @Test
    void should_return400_when_serviceRejectsName() throws Exception {
        // given
        when(jmxViewerService.getMBean(any(), any())).thenThrow(new ValidationException("Invalid ObjectName"));

        // when
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(MBEAN).param("name", "java.lang:*")
                        .header("Authorization", bearer("JMX_VIEWER_READ")))
                .andExpect(status().isBadRequest())
                .andReturn();

        // then
        assertNoStackTrace(result);
    }

    @Test
    void should_return400_when_nameParameterIsMissing() throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(MBEAN)
                        .header("Authorization", bearer("JMX_VIEWER_READ")))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertNoStackTrace(result);
    }

    @Test
    void should_return404_when_mbeanIsNotRegistered() throws Exception {
        // given
        when(jmxViewerService.getMBean(any(), any())).thenThrow(new EntityNotFoundException("MBean not found"));

        // when
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(MBEAN).param("name", "a:type=B")
                        .header("Authorization", bearer("JMX_VIEWER_READ")))
                .andExpect(status().isNotFound())
                .andReturn();

        // then
        assertNoStackTrace(result);
    }

    @Test
    void should_return500WithoutDetails_when_serviceFailsUnexpectedly() throws Exception {
        // given
        when(jmxViewerService.listDomains(any())).thenThrow(new IllegalStateException("boom"));

        // when
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(DOMAINS)
                        .header("Authorization", bearer("JMX_VIEWER_READ")))
                .andExpect(status().isInternalServerError())
                .andReturn();

        // then
        assertNoStackTrace(result);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("boom");
    }

    @Test
    void should_return401_when_noToken() throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(DOMAINS))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertNoStackTrace(result);
    }

    @Test
    void should_return403_when_userLacksJmxViewerRead() throws Exception {
        for (String path : new String[] {DOMAINS, BASE + "/mbeans", MBEAN}) {
            MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(path).param("name", "a:type=B")
                            .header("Authorization", bearer("USER_READ")))
                    .andExpect(status().isForbidden())
                    .andReturn();

            assertNoStackTrace(result);
        }
    }

    @Test
    void should_return405_when_writeMethodWithAuthority() throws Exception {
        for (HttpMethod method : new HttpMethod[] {HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE}) {
            for (String path : new String[] {DOMAINS, MBEAN}) {
                MvcResult result = mockMvc.perform(MockMvcRequestBuilders.request(method, path)
                                .header("Authorization", bearer("JMX_VIEWER_READ")))
                        .andExpect(status().isMethodNotAllowed())
                        .andReturn();

                assertNoStackTrace(result);
            }
        }
    }

    @Test
    void should_return401_when_writeMethodWithoutToken() throws Exception {
        for (HttpMethod method : new HttpMethod[] {HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE}) {
            mockMvc.perform(MockMvcRequestBuilders.request(method, DOMAINS))
                    .andExpect(status().isUnauthorized());
        }
    }

    private static void assertNoStackTrace(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("stackTrace")
                .doesNotContain("\tat ")
                .doesNotContain("at org.")
                .doesNotContain("at java.")
                .doesNotContain("Exception:");
    }
}
