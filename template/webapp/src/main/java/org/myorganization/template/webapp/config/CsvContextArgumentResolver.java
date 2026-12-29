package org.myorganization.template.webapp.config;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;

import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.helper.csv.CsvContext;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import lombok.RequiredArgsConstructor;

/**
 * Builds the {@link CsvContext} of an export endpoint from the request: language ({@code lang}
 * parameter) and time zone ({@code timeZone} parameter) come from the user's session in the
 * dashboard; separator and row limit come from {@link ReportProperties}.
 * Unknown or invalid values fall back to English and UTC.
 */
@Component
@RequiredArgsConstructor
public class CsvContextArgumentResolver implements HandlerMethodArgumentResolver {

    private final ReportProperties reportProperties;

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return CsvContext.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Locale locale = parseLocale(webRequest.getParameter("lang"));
        ZoneId zone = parseZone(webRequest.getParameter("timeZone"));
        return new CsvContext(locale, zone, reportProperties.getCsvSeparator(), reportProperties.getMaxExportRows());
    }

    private static Locale parseLocale(String lang) {
        if (lang == null || lang.isBlank()) {
            return Locale.ENGLISH;
        }
        Locale locale = Locale.forLanguageTag(lang.trim());
        return locale.getLanguage().isEmpty() ? Locale.ENGLISH : locale;
    }

    private static ZoneId parseZone(String timeZone) {
        if (timeZone == null || timeZone.isBlank()) {
            return ZoneId.of("UTC");
        }
        try {
            return ZoneId.of(timeZone.trim());
        } catch (DateTimeException e) {
            return ZoneId.of("UTC");
        }
    }
}
