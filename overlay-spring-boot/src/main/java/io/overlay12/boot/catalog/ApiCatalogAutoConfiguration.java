package io.overlay12.boot.catalog;

import io.overlay12.catalog.ApiCatalog;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** An independent, opt-in publisher. No Springdoc, Overlay engine or particular web stack is required. */
@AutoConfiguration
@ConditionalOnClass(ApiCatalog.class)
@ConditionalOnBooleanProperty(prefix = "openapi.catalog", name = "enabled")
@EnableConfigurationProperties(ApiCatalogProperties.class)
public class ApiCatalogAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    ApiCatalog apiCatalog(ApiCatalogProperties settings) {
        return settings.build();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication
    @ConditionalOnClass(name = "org.springframework.web.bind.annotation.RestController")
    static class WebConfiguration {
        @Bean
        @ConditionalOnMissingBean(name = "apiCatalogEndpoint")
        ApiCatalogEndpoint apiCatalogEndpoint(ApiCatalog catalog) {
            return new ApiCatalogEndpoint(catalog);
        }
    }
}
