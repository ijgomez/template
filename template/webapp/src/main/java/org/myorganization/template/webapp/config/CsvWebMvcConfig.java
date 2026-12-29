package org.myorganization.template.webapp.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import lombok.RequiredArgsConstructor;

/**
 * Registers the argument resolver that supplies the {@code CsvContext} to export endpoints.
 */
@Configuration
@RequiredArgsConstructor
public class CsvWebMvcConfig implements WebMvcConfigurer {

    private final CsvContextArgumentResolver csvContextArgumentResolver;

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(csvContextArgumentResolver);
    }
}
