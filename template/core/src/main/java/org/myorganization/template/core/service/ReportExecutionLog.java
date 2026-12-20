package org.myorganization.template.core.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.enums.ReportFilterType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Structured execution log of reports (RNF-2.2): user, report, masked parameters, duration and outcome.
 * <p>
 * It uses a dedicated logger ({@value #LOGGER_NAME}) instead of {@code @Auditable}: the audit
 * aspect only records successful calls and is meant for administrative changes, while report
 * runs are frequent reads that must also be traced when they fail. The SQL is never logged.
 * <p>
 * <b>Sensitive value rule.</b> A parameter value is replaced by {@value #MASK} when the filter name
 * (case-insensitive) contains any of {@link #SENSITIVE_NAME_PARTS}. Values of {@code TEXT} filters
 * (free text, may hold personal data) are truncated to {@value #MAX_TEXT_LENGTH} characters.
 * Values of other types (NUMBER, DATE, BOOLEAN, SELECT) are logged as they are. Line breaks and
 * control characters are replaced to prevent log forging.
 */
final class ReportExecutionLog {

    static final String LOGGER_NAME = "report.execution";
    static final String MASK = "***";
    static final int MAX_TEXT_LENGTH = 20;
    static final Set<String> SENSITIVE_NAME_PARTS =
            Set.of("password", "pwd", "pass", "token", "secret", "dni", "nif", "email", "mail");

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    private ReportExecutionLog() {
    }

    /**
     * Logs one execution or export.
     *
     * @param operation "EXECUTE" or "EXPORT"
     * @param userId    the requesting user
     * @param reportId  the report identifier
     * @param params    the filter values received, may be null
     * @param defs      the filter definitions of the report, empty if it has none
     * @param startNanos {@link System#nanoTime()} taken when the operation started
     * @param error     the failure, or null if the operation succeeded
     */
    static void log(String operation, Long userId, Long reportId, Map<String, Object> params,
            List<FilterDef> defs, long startNanos, Throwable error) {
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        String maskedParams = maskParameters(params, defs).toString();
        if (error == null) {
            LOG.info("report-run operation={} user={} report={} params={} durationMs={} status=OK",
                    operation, userId, reportId, maskedParams, millis);
        } else {
            LOG.warn("report-run operation={} user={} report={} params={} durationMs={} status=ERROR error={}",
                    operation, userId, reportId, maskedParams, millis, error.getClass().getSimpleName());
        }
    }

    /** Returns the parameters with sensitive values masked, following the rule of this class. */
    static Map<String, String> maskParameters(Map<String, Object> params, List<FilterDef> defs) {
        Map<String, String> masked = new TreeMap<>();
        if (params == null) {
            return masked;
        }
        params.forEach((name, value) -> masked.put(clean(name), maskValue(name, value, defs)));
        return masked;
    }

    private static String maskValue(String name, Object value, List<FilterDef> defs) {
        if (value == null) {
            return "null";
        }
        if (isSensitiveName(name)) {
            return MASK;
        }
        String text = clean(String.valueOf(value));
        boolean isText = defs != null && defs.stream()
                .anyMatch(d -> d.name().equals(name) && d.type() == ReportFilterType.TEXT);
        if (isText && text.length() > MAX_TEXT_LENGTH) {
            return text.substring(0, MAX_TEXT_LENGTH) + "...";
        }
        return text;
    }

    private static boolean isSensitiveName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return SENSITIVE_NAME_PARTS.stream().anyMatch(lower::contains);
    }

    private static String clean(String text) {
        return text == null ? "null" : text.replaceAll("\\p{Cntrl}", " ");
    }
}
