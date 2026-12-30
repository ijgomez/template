package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * Unit tests for {@link JmxViewerProperties}: defaults and overriding of the sensitive patterns.
 */
class JmxViewerPropertiesTest {

    private static final String PREFIX = "template.jmx-viewer";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private JmxViewerProperties bind(Map<String, Object> source) {
        return new Binder(new MapConfigurationPropertySource(source))
                .bind(PREFIX, JmxViewerProperties.class)
                .orElseGet(JmxViewerProperties::new);
    }

    @Test
    void should_applyDefaults_when_instantiated() {
        // given
        var properties = new JmxViewerProperties();

        // then
        assertThat(properties.getMaxValueLength()).isEqualTo(10_000);
        assertThat(properties.getMaxCollectionItems()).isEqualTo(500);
        assertThat(properties.getMaxDepth()).isEqualTo(6);
        assertThat(properties.getSensitivePatterns())
                .containsExactly("password", "secret", "token", "credential", "key");
        assertThat(validator.validate(properties)).isEmpty();
    }

    @Test
    void should_keepDefaults_when_nothingIsConfigured() {
        // when
        var properties = bind(Map.of());

        // then
        assertThat(properties.getSensitivePatterns())
                .containsExactly("password", "secret", "token", "credential", "key");
        assertThat(properties.getMaxDepth()).isEqualTo(6);
    }

    @Test
    void should_overrideSensitivePatterns_when_configured() {
        // when
        var properties = bind(Map.of(
                PREFIX + ".sensitive-patterns[0]", "pwd",
                PREFIX + ".sensitive-patterns[1]", "apikey"));

        // then
        assertThat(properties.getSensitivePatterns()).containsExactly("pwd", "apikey");
        assertThat(properties.getMaxValueLength()).isEqualTo(10_000);
    }

    @Test
    void should_overrideLimits_when_configured() {
        // when
        var properties = bind(Map.of(
                PREFIX + ".max-value-length", "20",
                PREFIX + ".max-collection-items", "5",
                PREFIX + ".max-depth", "2"));

        // then
        assertThat(properties.getMaxValueLength()).isEqualTo(20);
        assertThat(properties.getMaxCollectionItems()).isEqualTo(5);
        assertThat(properties.getMaxDepth()).isEqualTo(2);
    }

    @Test
    void should_failValidation_when_patternsEmptyOrLimitInvalid() {
        // given
        var properties = new JmxViewerProperties();
        properties.setSensitivePatterns(List.of());
        properties.setMaxDepth(0);

        // then
        assertThat(validator.validate(properties)).hasSize(2);
    }
}
