package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.enums.ReportFilterType;

/** RNF-2.2: the execution log masks sensitive values and never forges lines. */
class ReportExecutionLogTest {

    private static FilterDef text(String name) {
        return new FilterDef(name, "l", ReportFilterType.TEXT, false, null, null);
    }

    @Test
    void should_maskValues_whenNameIsSensitive() {
        // given
        Map<String, Object> params = Map.of("userPassword", "s3cret", "API_TOKEN", "abc", "Email", "a@b.c",
                "dni", "12345678Z", "other", "visible");

        // when
        Map<String, String> masked = ReportExecutionLog.maskParameters(params, List.of());

        // then
        assertThat(masked).containsEntry("userPassword", ReportExecutionLog.MASK)
                .containsEntry("API_TOKEN", ReportExecutionLog.MASK)
                .containsEntry("Email", ReportExecutionLog.MASK)
                .containsEntry("dni", ReportExecutionLog.MASK)
                .containsEntry("other", "visible");
        assertThat(masked.values()).doesNotContain("s3cret", "abc", "a@b.c", "12345678Z");
    }

    @Test
    void should_truncateTextFilters_butNotOtherTypes() {
        // given
        String longText = "a".repeat(ReportExecutionLog.MAX_TEXT_LENGTH + 10);
        Map<String, Object> params = Map.of("name", longText, "amount", longText);
        List<FilterDef> defs = List.of(text("name"),
                new FilterDef("amount", "l", ReportFilterType.NUMBER, false, null, null));

        // when
        Map<String, String> masked = ReportExecutionLog.maskParameters(params, defs);

        // then
        assertThat(masked).containsEntry("name", "a".repeat(ReportExecutionLog.MAX_TEXT_LENGTH) + "...")
                .containsEntry("amount", longText);
    }

    @Test
    void should_replaceControlCharacters_toAvoidLogForging() {
        // given
        Map<String, Object> params = Map.of("note", "x\nreport-run user=admin status=OK");

        // when
        Map<String, String> masked = ReportExecutionLog.maskParameters(params, List.of());

        // then
        assertThat(masked.get("note")).doesNotContain("\n").doesNotContain("\r");
    }

    @Test
    void should_renderNullValuesAndNullParams() {
        Map<String, Object> params = new HashMap<>();
        params.put("a", null);

        assertThat(ReportExecutionLog.maskParameters(params, null)).containsEntry("a", "null");
        assertThat(ReportExecutionLog.maskParameters(null, null)).isEmpty();
    }

    @Test
    void should_notThrow_whenLoggingSuccessAndFailure() {
        long start = System.nanoTime();

        assertThatCode(() -> {
            ReportExecutionLog.log("EXECUTE", 1L, 2L, Map.of("a", "b"), List.of(), start, null);
            ReportExecutionLog.log("EXPORT", 1L, 2L, null, null, start, new IllegalStateException("boom"));
        }).doesNotThrowAnyException();
    }
}
