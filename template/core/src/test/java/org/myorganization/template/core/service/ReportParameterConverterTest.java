package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.enums.ReportFilterType;
import org.myorganization.template.domain.exception.ValidationException;

/** Property 5: valid values are converted to their Java type, invalid ones raise a ValidationException. */
class ReportParameterConverterTest {

    private final ReportParameterConverter converter = new ReportParameterConverter();

    private static FilterDef filter(String name, ReportFilterType type, boolean required) {
        return new FilterDef(name, "label." + name, type, required, null, null);
    }

    private static FilterDef select(String name, boolean required, String... options) {
        return new FilterDef(name, "label." + name, ReportFilterType.SELECT, required, List.of(options), null);
    }

    static Stream<Arguments> validValues() {
        return Stream.of(
                Arguments.of(filter("f", ReportFilterType.TEXT, false), "hello", "hello"),
                Arguments.of(filter("f", ReportFilterType.TEXT, false), "  padded  ", "padded"),
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), "12.50", new BigDecimal("12.50")),
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), "-3", new BigDecimal("-3")),
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), 7, new BigDecimal("7")),
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), new BigDecimal("1E+3"),
                        new BigDecimal("1000")),
                Arguments.of(filter("f", ReportFilterType.DATE, false), "2026-02-28", LocalDate.of(2026, 2, 28)),
                Arguments.of(filter("f", ReportFilterType.BOOLEAN, false), "true", Boolean.TRUE),
                Arguments.of(filter("f", ReportFilterType.BOOLEAN, false), "FALSE", Boolean.FALSE),
                Arguments.of(filter("f", ReportFilterType.BOOLEAN, false), true, Boolean.TRUE),
                Arguments.of(select("f", false, "ACTIVE", "LOCKED"), "LOCKED", "LOCKED"));
    }

    @ParameterizedTest
    @MethodSource("validValues")
    void should_convertToJavaType_when_valueIsValid(FilterDef filter, Object raw, Object expected) {
        // given
        Map<String, Object> values = Map.of("f", raw);

        // when
        Map<String, Object> result = converter.convert(List.of(filter), values);

        // then
        assertThat(result).containsEntry("f", expected);
    }

    static Stream<Arguments> invalidValues() {
        return Stream.of(
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), "abc"),
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), "1;DROP TABLE t"),
                Arguments.of(filter("f", ReportFilterType.NUMBER, false), "1,5"),
                Arguments.of(filter("f", ReportFilterType.DATE, false), "28/02/2026"),
                Arguments.of(filter("f", ReportFilterType.DATE, false), "2026-02-30"),
                Arguments.of(filter("f", ReportFilterType.DATE, false), "not a date"),
                Arguments.of(filter("f", ReportFilterType.BOOLEAN, false), "yes"),
                Arguments.of(filter("f", ReportFilterType.BOOLEAN, false), "1"),
                Arguments.of(select("f", false, "ACTIVE", "LOCKED"), "DELETED"),
                Arguments.of(select("f", false, "ACTIVE", "LOCKED"), "active"),
                Arguments.of(select("f", false), "ANY"),
                Arguments.of(new FilterDef("f", "l", ReportFilterType.SELECT, false, null, null), "ANY"),
                Arguments.of(select("f", false, "A"), "A' OR '1'='1"));
    }

    @ParameterizedTest
    @MethodSource("invalidValues")
    void should_throwValidationException_when_valueIsInvalid(FilterDef filter, Object raw) {
        // given
        Map<String, Object> values = Map.of("f", raw);

        // when / then
        List<FilterDef> filters = List.of(filter);
        assertThatThrownBy(() -> converter.convert(filters, values))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Invalid filter values")
                .hasMessageContaining("f")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(String.valueOf(raw)));
    }

    @Test
    void should_throwValidationException_when_mandatoryFilterIsMissing() {
        // given
        List<FilterDef> filters = List.of(filter("from", ReportFilterType.DATE, true),
                filter("name", ReportFilterType.TEXT, true), filter("opt", ReportFilterType.TEXT, false));

        // when / then
        Map<String, Object> values = Map.of();
        assertThatThrownBy(() -> converter.convert(filters, values))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Missing mandatory filters: from, name");
    }

    @Test
    void should_treatBlankAsMissing_when_filterIsMandatory() {
        // given
        Map<String, Object> values = new HashMap<>();
        values.put("name", "   ");

        // when / then
        List<FilterDef> filters = List.of(filter("name", ReportFilterType.TEXT, true));
        assertThatThrownBy(() -> converter.convert(filters, values))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void should_useDefaultValue_when_valueIsNotSupplied() {
        // given
        FilterDef withDefault = new FilterDef("days", "l", ReportFilterType.NUMBER, true, null, "30");

        // when
        Map<String, Object> result = converter.convert(List.of(withDefault), Map.of());

        // then
        assertThat(result).containsEntry("days", new BigDecimal("30"));
    }

    @Test
    void should_preferSuppliedValue_overDefaultValue() {
        // given
        FilterDef withDefault = new FilterDef("days", "l", ReportFilterType.NUMBER, false, null, "30");

        // when
        Map<String, Object> result = converter.convert(List.of(withDefault), Map.of("days", "5"));

        // then
        assertThat(result).containsEntry("days", new BigDecimal("5"));
    }

    @Test
    void should_bindNull_when_optionalFilterIsNotSupplied() {
        // given
        List<FilterDef> filters = List.of(filter("a", ReportFilterType.TEXT, false),
                filter("b", ReportFilterType.DATE, false));

        // when
        Map<String, Object> result = converter.convert(filters, null);

        // then
        assertThat(result).containsOnlyKeys("a", "b").containsEntry("a", null).containsEntry("b", null);
    }

    @Test
    void should_ignoreUndeclaredValues() {
        // given
        List<FilterDef> filters = List.of(filter("a", ReportFilterType.TEXT, false));

        // when
        Map<String, Object> result = converter.convert(filters, Map.of("a", "x", "injected", "1; DROP"));

        // then
        assertThat(result).containsOnlyKeys("a");
    }

    @Test
    void should_returnEmpty_when_noFiltersDeclared() {
        assertThat(converter.convert(null, Map.of("a", "x"))).isEmpty();
        assertThat(converter.convert(List.of(), Map.of("a", "x"))).isEmpty();
    }

    @Test
    void should_acceptOnlyDeclaredOption_when_selectIsOutOfOptions() {
        // given
        FilterDef status = select("status", true, "ACTIVE", "LOCKED");

        // when / then
        assertThat(converter.convert(List.of(status), Map.of("status", "ACTIVE"))).containsEntry("status", "ACTIVE");
        List<FilterDef> filters = List.of(status);
        Map<String, Object> values = Map.of("status", "UNKNOWN");
        assertThatThrownBy(() -> converter.convert(filters, values))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("UNKNOWN"));
    }

    @Test
    void should_reportMissingBeforeInvalid_andListAllInvalidNames() {
        // given
        List<FilterDef> filters = List.of(filter("n", ReportFilterType.NUMBER, false),
                filter("d", ReportFilterType.DATE, false));

        // when / then
        Map<String, Object> values = Map.of("n", "x", "d", "y");
        assertThatThrownBy(() -> converter.convert(filters, values))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Invalid filter values: n, d");
    }
}
