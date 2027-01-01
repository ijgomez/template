package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.helper.SqlDialect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.env.MockEnvironment;

/** Configuration rules of the report datasources (RF-3.6, RF-3.7). */
class ReportDataSourceRegistryTest {

    @SuppressWarnings("unchecked")
    private static ObjectProvider<DataSource> mainDataSource(DataSource dataSource) {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        when(provider.getIfUnique()).thenReturn(dataSource);
        return provider;
    }

    private static MockEnvironment profile(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    private static ReportProperties.DataSource config(String url) {
        ReportProperties.DataSource config = new ReportProperties.DataSource();
        config.setUrl(url);
        config.setUsername("reader");
        config.setPassword("pwd");
        return config;
    }

    @Test
    void should_reuseMainDataSourceAsDefault_inLocalProfile() {
        // when
        ReportDataSourceRegistry registry = new ReportDataSourceRegistry(new ReportProperties(),
                mainDataSource(mock(DataSource.class)), profile("local"));

        // then
        assertThat(registry.exists("default")).isTrue();
        assertThat(registry.names()).containsExactly("default");
        assertThat(registry.getDialect("default")).isEqualTo(SqlDialect.POSTGRESQL);
        assertThat(registry.getTemplate("default")).isNotNull();
    }

    @Test
    void should_failToStart_whenDefaultIsMissing_outsideLocalAndTest() {
        ReportProperties properties = new ReportProperties();
        ObjectProvider<DataSource> main = mainDataSource(mock(DataSource.class));
        MockEnvironment env = profile("pro");

        assertThatThrownBy(() -> new ReportDataSourceRegistry(properties, main, env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("default");
    }

    @Test
    void should_failToStart_whenNoMainDataSourceInLocal() {
        ReportProperties properties = new ReportProperties();
        ObjectProvider<DataSource> main = mainDataSource(null);
        MockEnvironment env = profile("local");

        assertThatThrownBy(() -> new ReportDataSourceRegistry(properties, main, env))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void should_failToStart_whenTimeoutIsNotPositive() {
        ReportProperties properties = new ReportProperties();
        properties.setStatementTimeout(Duration.ZERO);

        ObjectProvider<DataSource> main = mainDataSource(mock(DataSource.class));
        MockEnvironment env = profile("local");

        assertThatThrownBy(() -> new ReportDataSourceRegistry(properties, main, env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("statement-timeout");
    }

    @Test
    void should_failToStart_whenNameIsInvalid_withoutLeakingCredentials() {
        ReportProperties properties = new ReportProperties();
        properties.getDatasources().put("bad name;", config("jdbc:postgresql://localhost:1/db"));

        ObjectProvider<DataSource> main = mainDataSource(null);
        MockEnvironment env = profile("local");

        assertThatThrownBy(() -> new ReportDataSourceRegistry(properties, main, env))
                .isInstanceOf(IllegalStateException.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("pwd"));
    }

    @Test
    void should_failToStart_whenUrlIsMissing() {
        ReportProperties properties = new ReportProperties();
        properties.getDatasources().put("default", config(" "));

        ObjectProvider<DataSource> main = mainDataSource(null);
        MockEnvironment env = profile("pro");

        assertThatThrownBy(() -> new ReportDataSourceRegistry(properties, main, env))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("url");
    }

    @Test
    void should_createDeclaredDataSources_withoutConnectingAtStartup() {
        // given
        ReportProperties properties = new ReportProperties();
        properties.getDatasources().put("default", config("jdbc:postgresql://localhost:1/db"));
        properties.getDatasources().put("reporting", config("jdbc:postgresql://localhost:1/other"));

        // when
        ReportDataSourceRegistry registry = new ReportDataSourceRegistry(properties, mainDataSource(null), profile("pro"));

        // then
        try {
            assertThat(registry.names()).containsExactly("default", "reporting");
            assertThat(registry.exists("reporting")).isTrue();
            assertThat(registry.exists("other")).isFalse();
            assertThat(registry.exists(null)).isFalse();
        } finally {
            registry.destroy();
        }
    }

    @Test
    void should_throw_whenResolvingUnknownDataSource() {
        ReportDataSourceRegistry registry = new ReportDataSourceRegistry(new ReportProperties(),
                mainDataSource(mock(DataSource.class)), profile("test"));

        assertThatThrownBy(() -> registry.getTemplate("nope")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registry.getDialect(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
