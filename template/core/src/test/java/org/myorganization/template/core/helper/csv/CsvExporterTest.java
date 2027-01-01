package org.myorganization.template.core.helper.csv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.myorganization.template.domain.exception.ValidationException;

/**
 * Unit tests for {@link CsvExporter} and {@link CsvContext}.
 */
class CsvExporterTest {

    private record Row(String name, Boolean flag, OffsetDateTime at, Integer n) {
    }

    private static final List<CsvColumn<Row>> COLUMNS = List.of(
            CsvColumn.of("users.username", Row::name),
            CsvColumn.of("users.locked", Row::flag),
            CsvColumn.of("users.lastAccess", Row::at),
            CsvColumn.of("parameters.value", Row::n));

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Test
    void write_shouldProduceUtf8WithBom_andSpanishHeadersAndLabels() {
        CsvContext ctx = new CsvContext(Locale.forLanguageTag("es"), ZoneId.of("Europe/Madrid"), ";", 10);
        List<Row> rows = List.of(new Row("Año €", true, OffsetDateTime.of(2026, 7, 1, 10, 0, 0, 0, ZoneOffset.UTC), -5));

        byte[] bytes = CsvExporter.write(rows, COLUMNS, ctx);

        assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        assertThat(text(bytes)).isEqualTo("""
                \uFEFFUsuario;Bloqueada;\u00DAltimo acceso;Valor\r
                A\u00F1o \u20AC;S\u00ED;2026-07-01 12:00:00;-5\r
                """);
    }

    @Test
    void write_shouldUseEnglishForUnknownLanguage_andQuoteSeparatorsAndNeutralizeFormulas() {
        CsvContext ctx = new CsvContext(Locale.forLanguageTag("fr"), ZoneId.of("UTC"), ",", 10);
        List<Row> rows = List.of(
                new Row("a,b", false, null, null),
                new Row("=SUM(A1)", null, null, 3));

        String csv = text(CsvExporter.write(rows, COLUMNS, ctx));

        assertThat(csv).isEqualTo("""
                \uFEFFUsername,Locked,Last Access,Value\r
                "a,b",No,,\r
                '=SUM(A1),,,3\r
                """);
    }

    @Test
    void write_shouldRejectMoreRowsThanTheLimit() {
        CsvContext ctx = new CsvContext(Locale.ENGLISH, ZoneId.of("UTC"), ",", 1);
        List<Row> rows = List.of(new Row("a", true, null, 1), new Row("b", true, null, 2));

        assertThatThrownBy(() -> CsvExporter.write(rows, COLUMNS, ctx))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("maximum of 1");
    }
}
