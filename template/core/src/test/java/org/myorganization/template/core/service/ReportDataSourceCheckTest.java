package org.myorganization.template.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myorganization.template.domain.dto.QueryDef;
import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.myorganization.template.domain.enums.ReportQueryLanguage;

/** Property 8: only a datasource declared on the server is accepted. */
class ReportDataSourceCheckTest {

    private ReportDataSourceRegistry registry;
    private ReportDataSourceCheck check;

    @BeforeEach
    void setUp() {
        registry = mock(ReportDataSourceRegistry.class);
        when(registry.exists("default")).thenReturn(true);
        when(registry.exists("reporting")).thenReturn(true);
        check = new ReportDataSourceCheck(registry);
    }

    private static ReportDefinitionDocument document(String dataSource) {
        return new ReportDefinitionDocument(1, List.of(),
                new QueryDef(ReportQueryLanguage.SQL, dataSource, "SELECT 1"), List.of());
    }

    @Test
    void should_accept_configuredDataSources() {
        assertThat(check.check(document("default"))).isEmpty();
        assertThat(check.check(document("reporting"))).isEmpty();
    }

    @Test
    void should_acceptMissingName_asDefault() {
        assertThat(check.check(document(null))).isEmpty();
    }

    @Test
    void should_reject_unknownDataSource_withoutEchoingName() {
        List<String> errors = check.check(document("jdbc:postgresql://evil/db"));

        assertThat(errors).containsExactly("The datasource is not configured");
    }

    @Test
    void should_ignore_missingDocumentOrQuery() {
        assertThat(check.check(null)).isEmpty();
        assertThat(check.check(new ReportDefinitionDocument(1, List.of(), null, List.of()))).isEmpty();
    }
}
