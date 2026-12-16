package io.overlay12.boot;

import java.io.IOException;

import io.overlay12.OverlayProcessor;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;

/** Activates only when the optional engine is present. No web stack is required. */
@AutoConfiguration
@ConditionalOnClass(OverlayProcessor.class)
@ConditionalOnBooleanProperty(prefix = "openapi.overlay", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(OverlayProperties.class)
public class OverlayAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    OverlayProcessor overlayProcessor() {
        return new OverlayProcessor();
    }

    @Bean
    @ConditionalOnMissingBean
    OverlaySourceLoader overlaySourceLoader(ResourceLoader resources) {
        return new SpringResourceOverlayLoader(resources);
    }

    @Bean
    @ConditionalOnMissingBean(OverlayDocumentTransformer.class)
    OverlayPipeline overlayPipeline(OverlayProcessor processor, OverlayProperties properties, OverlaySourceLoader loader)
            throws IOException {
        return new OverlayPipeline(processor, properties, loader);
    }
}
