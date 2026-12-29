package org.myorganization.template.webapp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

/**
 * Unit tests for {@link CsvContextArgumentResolver}.
 */
class CsvContextArgumentResolverTest {

    private CsvContextArgumentResolver resolver;

    @BeforeEach
    void setUp() {
        ReportProperties properties = new ReportProperties();
        properties.setCsvSeparator(";");
        properties.setMaxExportRows(50);
        resolver = new CsvContextArgumentResolver(properties);
    }

    private CsvContext resolve(String lang, String timeZone) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (lang != null) {
            request.setParameter("lang", lang);
        }
        if (timeZone != null) {
            request.setParameter("timeZone", timeZone);
        }
        return (CsvContext) resolver.resolveArgument(null, null, new ServletWebRequest(request), null);
    }

    @Test
    void resolve_shouldReadLanguageAndTimeZoneFromRequest_andSettingsFromProperties() {
        CsvContext ctx = resolve("es", "Europe/Madrid");

        assertThat(ctx.locale()).isEqualTo(Locale.forLanguageTag("es"));
        assertThat(ctx.zone()).isEqualTo(ZoneId.of("Europe/Madrid"));
        assertThat(ctx.separator()).isEqualTo(";");
        assertThat(ctx.maxRows()).isEqualTo(50);
    }

    @Test
    void resolve_shouldFallBackToEnglishAndUtc_whenMissingOrInvalid() {
        assertThat(resolve(null, null).locale()).isEqualTo(Locale.ENGLISH);
        assertThat(resolve(null, null).zone()).isEqualTo(ZoneId.of("UTC"));
        assertThat(resolve("", "Not/AZone").locale()).isEqualTo(Locale.ENGLISH);
        assertThat(resolve("", "Not/AZone").zone()).isEqualTo(ZoneId.of("UTC"));
    }
}
