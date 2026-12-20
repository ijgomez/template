package org.myorganization.template.core.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.sql.DataSource;

import org.myorganization.template.core.config.ReportProperties;
import org.myorganization.template.core.helper.SqlDialect;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import lombok.extern.slf4j.Slf4j;

/**
 * Resolves the name of a report datasource to its {@link NamedParameterJdbcTemplate} and
 * {@link SqlDialect}. Connections are read-only and every statement is limited by
 * {@code template.reports.statement-timeout}.
 *
 * <p>Credentials are never logged.
 */
@Slf4j
@Component
public class ReportDataSourceRegistry implements DisposableBean {

    /** Name of the mandatory datasource. */
    public static final String DEFAULT = "default";

    private record Entry(NamedParameterJdbcTemplate template, SqlDialect dialect) {
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Set<HikariDataSource> ownedPools = new java.util.HashSet<>();

    /**
     * Spring constructor.
     *
     * @param properties the {@code template.reports.*} settings
     * @param mainDataSource the main application datasource (used as {@code default} in
     *                       {@code local}/{@code test} when none is declared)
     * @param environment the environment (active profiles)
     */
    public ReportDataSourceRegistry(ReportProperties properties,
            ObjectProvider<DataSource> mainDataSource, Environment environment) {
        Duration timeout = properties.getStatementTimeout();
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalStateException("template.reports.statement-timeout must be positive");
        }
        properties.getDatasources().forEach((name, config) -> {
            validateName(name);
            if (config.getUrl() == null || config.getUrl().isBlank()) {
                throw new IllegalStateException(
                        "template.reports.datasources." + name + ".url is required");
            }
            SqlDialect dialect = config.getDialect() == null ? SqlDialect.POSTGRESQL : config.getDialect();
            HikariDataSource pool = createPool(name, config, dialect, timeout);
            ownedPools.add(pool);
            entries.put(name, entry(pool, dialect, timeout));
        });
        if (!entries.containsKey(DEFAULT)) {
            DataSource main = environment.acceptsProfiles(Profiles.of("local", "test"))
                    ? mainDataSource.getIfUnique() : null;
            if (main == null) {
                throw new IllegalStateException(
                        "template.reports.datasources.default is required");
            }
            entries.put(DEFAULT, entry(new ReadOnlyDataSource(main), SqlDialect.POSTGRESQL, timeout));
            log.info("Report datasource 'default' reuses the main datasource");
        }
        log.info("Report datasources configured: {}", new TreeSet<>(entries.keySet()));
    }

    /**
     * Tells whether a datasource is configured.
     *
     * @param name the datasource name
     * @return {@code true} if it exists
     */
    public boolean exists(String name) {
        return name != null && entries.containsKey(name);
    }

    /**
     * Returns the template of a datasource.
     *
     * @param name the datasource name
     * @return the template (read-only connections, statement timeout applied)
     * @throws IllegalArgumentException if the datasource is not configured
     */
    public NamedParameterJdbcTemplate getTemplate(String name) {
        return require(name).template();
    }

    /**
     * Returns the dialect of a datasource.
     *
     * @param name the datasource name
     * @return the dialect
     * @throws IllegalArgumentException if the datasource is not configured
     */
    public SqlDialect getDialect(String name) {
        return require(name).dialect();
    }

    /**
     * Returns the configured datasource names.
     *
     * @return the sorted names
     */
    public Set<String> names() {
        return new TreeSet<>(entries.keySet());
    }

    @Override
    public void destroy() {
        ownedPools.forEach(HikariDataSource::close);
    }

    private Entry require(String name) {
        Entry entry = name == null ? null : entries.get(name);
        if (entry == null) {
            throw new IllegalArgumentException("Report datasource is not configured");
        }
        return entry;
    }

    private static void validateName(String name) {
        if (name == null || !name.matches("[A-Za-z][A-Za-z0-9_-]*")) {
            throw new IllegalStateException("Invalid report datasource name in template.reports.datasources");
        }
    }

    private static Entry entry(DataSource dataSource, SqlDialect dialect, Duration timeout) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.setQueryTimeout((int) Math.max(1, (timeout.toMillis() + 999) / 1000));
        return new Entry(new NamedParameterJdbcTemplate(jdbc), dialect);
    }

    private static HikariDataSource createPool(String name, ReportProperties.DataSource config,
            SqlDialect dialect, Duration timeout) {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("report-" + name);
        hikari.setJdbcUrl(config.getUrl());
        hikari.setUsername(config.getUsername());
        hikari.setPassword(config.getPassword());
        hikari.setReadOnly(true);
        hikari.setMaximumPoolSize(5);
        hikari.setInitializationFailTimeout(-1);
        if (dialect == SqlDialect.POSTGRESQL) {
            hikari.setConnectionInitSql("SET statement_timeout = " + timeout.toMillis());
        }
        return new HikariDataSource(hikari);
    }

    /** Hands out connections already marked read-only. */
    private static final class ReadOnlyDataSource extends DelegatingDataSource {

        ReadOnlyDataSource(DataSource target) {
            super(target);
        }

        @Override
        public Connection getConnection() throws SQLException {
            Connection connection = super.getConnection();
            connection.setReadOnly(true);
            return connection;
        }
    }
}
