package io.overlay12.boot;

import java.net.URI;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param enabled Whether to configure Overlay processing.
 * @param locations Ordered UTF-8 Spring resource locations of the Overlay documents.
 * @param documentUri Absolute retrieval URI used to match the OpenAPI document against extends.
 * @param failOnUnmatchedTarget Whether to reject an action that selects no nodes.
 */
@ConfigurationProperties("openapi.overlay")
public record OverlayProperties(
        @DefaultValue("true") boolean enabled,
        List<String> locations,
        @DefaultValue("memory:/openapi.yaml") URI documentUri,
        @DefaultValue("false") boolean failOnUnmatchedTarget) {

    @ConstructorBinding
    public OverlayProperties {
        locations = locations == null ? List.of() : List.copyOf(locations);
        if (locations.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("openapi.overlay.locations must not contain blank entries");
        }
        if (documentUri == null || !documentUri.isAbsolute() || documentUri.getRawFragment() != null) {
            throw new IllegalArgumentException("openapi.overlay.document-uri must be absolute without a fragment");
        }
    }

    /** Retains the original programmatic constructor. */
    public OverlayProperties(List<String> locations, URI documentUri, boolean failOnUnmatchedTarget) {
        this(true, locations, documentUri == null ? URI.create("memory:/openapi.yaml") : documentUri,
                failOnUnmatchedTarget);
    }
}
