package org.myorganization.template.webapp.config;

import java.util.TimeZone;

import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Configures the JVM default timezone to UTC.
 * <p>
 * Ensures all timestamp operations (JPA, JSON serialization, logging)
 * operate in UTC regardless of the host system's timezone.
 */
@Slf4j
@Configuration
public class TimezoneConfig {

    @PostConstruct
    public void init() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        log.info("JVM default timezone set to UTC");
    }

}
