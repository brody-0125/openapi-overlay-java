package io.overlay12.springdoc;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param enabled Whether to publish a separate Springdoc group.
 * @param group URL segment of the additional OpenAPI group.
 * @param displayName Optional name shown by Swagger UI.
 * @param pathsToMatch Springdoc path patterns to include, without the servlet context path.
 * @param pathsToExclude Springdoc path patterns excluded before the overlay runs.
 */
@ConfigurationProperties("openapi.overlay.springdoc")
public record OverlaySpringdocProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("catalog") String group,
        String displayName,
        @DefaultValue("/**") List<String> pathsToMatch,
        List<String> pathsToExclude) {

    public OverlaySpringdocProperties {
        if (group == null || !group.matches("[A-Za-z0-9_-][A-Za-z0-9._-]*")) {
            throw new IllegalArgumentException("openapi.overlay.springdoc.group must be a non-empty URL segment");
        }
        pathsToMatch = pathsToMatch == null ? List.of("/**") : List.copyOf(pathsToMatch);
        pathsToExclude = pathsToExclude == null ? List.of() : List.copyOf(pathsToExclude);
        if (pathsToMatch.isEmpty() || pathsToMatch.stream().anyMatch(String::isBlank)
                || pathsToExclude.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Supply non-blank values for openapi.overlay.springdoc path patterns");
        }
    }
}
