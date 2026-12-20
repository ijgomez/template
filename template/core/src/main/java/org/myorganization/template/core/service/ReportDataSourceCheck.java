package org.myorganization.template.core.service;

import java.util.List;

import org.myorganization.template.domain.dto.ReportDefinitionDocument;
import org.springframework.stereotype.Component;

/** Rejects definitions whose datasource is not configured in {@code template.reports.datasources}. */
@Component
public class ReportDataSourceCheck implements ReportDefinitionCheck {

    private final ReportDataSourceRegistry registry;

    public ReportDataSourceCheck(ReportDataSourceRegistry registry) {
        this.registry = registry;
    }

    @Override
    public List<String> check(ReportDefinitionDocument document) {
        if (document == null || document.query() == null) {
            return List.of();
        }
        String name = document.query().dataSource() == null
                ? ReportDataSourceRegistry.DEFAULT : document.query().dataSource();
        if (registry.exists(name)) {
            return List.of();
        }
        return List.of("The datasource is not configured");
    }
}
