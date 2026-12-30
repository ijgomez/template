package org.myorganization.template.core.config;

import java.lang.management.ManagementFactory;

import javax.management.MBeanServer;

import org.myorganization.template.core.service.jmx.SensitiveValueMasker;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Beans of the JMX viewer.
 */
@Configuration
public class JmxViewerConfig {

    /**
     * Masker built from the configured sensitive patterns.
     *
     * @param jmxViewerProperties JMX viewer settings
     * @return the masker
     */
    @Bean
    public SensitiveValueMasker sensitiveValueMasker(JmxViewerProperties jmxViewerProperties) {
        return new SensitiveValueMasker(jmxViewerProperties.getSensitivePatterns());
    }

    /**
     * Platform MBean server of the local JVM, injected as a bean so it can be replaced in tests.
     *
     * @return the platform MBean server
     */
    @Bean
    public MBeanServer jmxViewerMBeanServer() {
        return ManagementFactory.getPlatformMBeanServer();
    }
}
