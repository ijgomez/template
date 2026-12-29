package org.myorganization.template.core.config;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.myorganization.template.core.helper.SqlDialect;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Report engine settings ({@code template.reports.*}).
 *
 * <p>The {@code default} datasource is mandatory; in the {@code local} and {@code test} profiles
 * it falls back to the main application datasource when it is not declared.
 */
@Getter
@Setter
@ToString
@Validated
@Component
@ConfigurationProperties(prefix = "template.reports")
public class ReportProperties {

    /** Maximum time a report statement may run before the database cancels it. */
    @NotNull
    private Duration statementTimeout = Duration.ofSeconds(30);

    /** Maximum number of rows written by a report export. */
    @Min(1)
    private int maxExportRows = 100_000;

    /** Field separator of CSV exports: comma, semicolon (Excel in es/de/fr locales) or pipe. */
    @NotNull
    @Pattern(regexp = "[,;|]")
    private String csvSeparator = ",";

    /** Read-only datasources by name. */
    @Valid
    private Map<String, DataSource> datasources = new LinkedHashMap<>();

    /** Connection settings of a report datasource. The password is excluded from {@code toString}. */
    @Getter
    @Setter
    @ToString(exclude = "password")
    public static class DataSource {

        /** JDBC URL. */
        private String url;

        /** Database user (should have read-only grants). */
        private String username;

        /** Database password. Never logged. */
        private String password;

        /** SQL dialect; {@link SqlDialect#POSTGRESQL} when omitted. */
        private SqlDialect dialect = SqlDialect.POSTGRESQL;
    }
}
