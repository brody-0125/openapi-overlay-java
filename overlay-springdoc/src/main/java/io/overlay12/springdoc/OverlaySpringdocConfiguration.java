package io.overlay12.springdoc;

import io.overlay12.boot.OverlayAutoConfiguration;
import io.overlay12.boot.OverlayDocumentTransformer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ImportRuntimeHints;

/** Register groups early enough for Springdoc's group detection and prototype-scoped caches. */
@AutoConfiguration(after = OverlayAutoConfiguration.class, beforeName = {
        "org.springdoc.core.configuration.SpringDocConfiguration",
        "org.springdoc.webmvc.core.configuration.MultipleOpenApiSupportConfiguration",
        "org.springdoc.webflux.core.configuration.MultipleOpenApiSupportConfiguration"
})
@ConditionalOnClass({GroupedOpenApi.class, ObjectMapperProvider.class, OverlayDocumentTransformer.class})
@ConditionalOnWebApplication
@ConditionalOnBean(OverlayDocumentTransformer.class)
@ConditionalOnBooleanProperty(prefix = "openapi.overlay", name = "enabled", matchIfMissing = true)
@ConditionalOnBooleanProperty(prefix = "springdoc.api-docs", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(OverlaySpringdocProperties.class)
@ImportRuntimeHints(SpringdocJson.Hints.class)
public class OverlaySpringdocConfiguration {

    @Bean
    @ConditionalOnMissingBean
    SpringdocOverlay springdocOverlay(OverlayDocumentTransformer pipeline, ObjectMapperProvider mappers) {
        return new SpringdocOverlay(pipeline, mappers);
    }

    @Bean
    @ConditionalOnMissingBean(name = "overlayApiGroup")
    @ConditionalOnBooleanProperty(prefix = "openapi.overlay.springdoc", name = "enabled")
    GroupedOpenApi overlayApiGroup(SpringdocOverlay overlay, OverlaySpringdocProperties properties) {
        return GroupedOpenApi.builder()
                .group(properties.group())
                .displayName(properties.displayName())
                .pathsToMatch(properties.pathsToMatch().toArray(String[]::new))
                .pathsToExclude(properties.pathsToExclude().toArray(String[]::new))
                .addOpenApiCustomizer(overlay.customizer())
                .build();
    }
}
