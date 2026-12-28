package org.myorganization.template.core.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * SQL editor settings ({@code template.sql-editor.*}).
 */
@Getter
@Setter
@ToString
@Validated
@Component
@ConfigurationProperties(prefix = "template.sql-editor")
public class SqlEditorProperties {

    /** Maximum number of rows returned per query; extra rows are discarded and flagged as truncated. */
    @Min(1)
    private int maxRows = 1000;

    /** Maximum time a statement may run before it is cancelled. */
    @NotNull
    private Duration statementTimeout = Duration.ofSeconds(30);

    /** Maximum length, in characters, of a submitted script. */
    @Min(1)
    private int maxScriptLength = 100_000;
}
