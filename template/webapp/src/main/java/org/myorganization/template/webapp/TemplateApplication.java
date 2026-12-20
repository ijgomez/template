package org.myorganization.template.webapp;

import org.myorganization.template.webapp.config.NativeQueryEnhancerSelector;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring Boot application entry point.
 * Extends SpringBootServletInitializer for WAR deployment.
 */
@SpringBootApplication(
    scanBasePackages = "org.myorganization.template",
    exclude = org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class
)
@EntityScan(basePackages = "org.myorganization.template.domain.entity")
@EnableJpaRepositories(basePackages = "org.myorganization.template.core.repository",
    queryEnhancerSelector = NativeQueryEnhancerSelector.class)
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
@EnableScheduling
public class TemplateApplication extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(TemplateApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(TemplateApplication.class, args);
    }

}
