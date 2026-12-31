package org.myorganization.template.core.audit;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuditMessagesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    private static ResourceBundle bundle(Locale locale) {
        return ResourceBundle.getBundle(AuditMessages.BUNDLE, locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    private static Set<String> placeholders(String pattern) {
        Set<String> found = new HashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(pattern);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    @DisplayName("the Spanish bundle has exactly the keys of the English bundle")
    void bundles_haveTheSameKeys() {
        assertThat(bundle(Locale.forLanguageTag("es")).keySet()).isEqualTo(bundle(Locale.ENGLISH).keySet());
    }

    @Test
    @DisplayName("every message uses the same placeholders in English and Spanish")
    void bundles_haveTheSamePlaceholders() {
        ResourceBundle en = bundle(Locale.ENGLISH);
        ResourceBundle es = bundle(Locale.forLanguageTag("es"));
        for (String key : en.keySet()) {
            assertThat(placeholders(es.getString(key))).as(key).isEqualTo(placeholders(en.getString(key)));
        }
    }

    @Test
    @DisplayName("english: returns the final English text, never the key")
    void english_returnsText() {
        assertThat(AuditMessages.english("audit.cluster.worker.taskNotFound", "FILES"))
                .isEqualTo("ClusterTask not found for name 'FILES'. Aborting execution.");
    }

    @Test
    @DisplayName("resolve: keeps argument text as is, including quotes and braces")
    void resolve_keepsArgumentsLiteral() {
        String sql = "SELECT '{0}' FROM t";

        assertThat(AuditMessages.resolve("audit.sqlEditor.execution", List.of("SUCCESS", sql), Locale.ENGLISH))
                .isEqualTo("[SUCCESS] " + sql);
    }

    @Test
    @DisplayName("resolve: Spanish text for a Spanish reader")
    void resolve_spanish() {
        assertThat(AuditMessages.resolve("audit.security.login.success", List.of(), Locale.forLanguageTag("es")))
                .isEqualTo("Inicio de sesi\u00f3n correcto");
    }

    @Test
    @DisplayName("resolve: a missing key is rendered as the key and its arguments")
    void resolve_missingKey() {
        assertThat(AuditMessages.resolve("audit.unknown", List.of("a", "b"), Locale.ENGLISH))
                .isEqualTo("audit.unknown [a, b]");
    }
}
