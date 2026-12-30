package org.myorganization.template.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.myorganization.template.domain.dto.ColumnDef;
import org.myorganization.template.domain.dto.FilterDef;
import org.myorganization.template.domain.dto.ParameterDTO;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportDefinitionDTO;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.enums.ParameterType;
import org.myorganization.template.domain.enums.ReportColumnType;
import org.myorganization.template.domain.enums.ReportFilterType;
import org.myorganization.template.domain.enums.ReportQueryLanguage;

/** The values stored in the Redis caches must survive a JSON round trip unchanged. */
class RedisCacheSerializationTest {

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 5, 4, 10, 30, 15, 0, ZoneOffset.UTC);

    @Test
    void should_roundTripParameter_when_serialized() {
        // given
        ParameterDTO parameter = new ParameterDTO(1L, "AUDIT_RETENTION_DAYS", "days", "30",
                ParameterType.INTEGER, true, NOW, NOW);

        // when / then
        assertThat(roundTrip(parameter, ParameterDTO.class)).isEqualTo(parameter);
    }

    @Test
    void should_roundTripReportDefinition_when_serialized() {
        // given
        ReportDefinitionDTO definition = new ReportDefinitionDTO(7L, 1, "{\"schemaVersion\":1}", NOW, NOW);

        // when / then
        assertThat(roundTrip(definition, ReportDefinitionDTO.class)).isEqualTo(definition);
    }

    @Test
    void should_roundTripReportDocument_when_serialized() {
        // given
        ReportDefinitionDocument document = new ReportDefinitionDocument(1,
                List.of(new FilterDef("name", "Name", ReportFilterType.values()[0], true, List.of("a", "b"), "a")),
                new QueryDef(ReportQueryLanguage.values()[0], "default", "select 1"),
                List.of(new ColumnDef("id", "Id", ReportColumnType.values()[0], true, false, "10%")));

        // when / then
        assertThat(roundTrip(document, ReportDefinitionDocument.class)).isEqualTo(document);
    }

    private static <T> T roundTrip(T value, Class<T> type) {
        var serializer = CacheConfig.redisValueSerializer(type);
        return serializer.deserialize(serializer.serialize(value));
    }
}
