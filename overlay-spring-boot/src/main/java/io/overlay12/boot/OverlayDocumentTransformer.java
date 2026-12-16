package io.overlay12.boot;

/**
 * Application extension point for replacing the entire configured document transformation.
 * Implementations used by Springdoc must return an OpenAPI JSON document and be thread-safe.
 */
@FunctionalInterface
public interface OverlayDocumentTransformer {
    String apply(String document);

    /** Whether a group can be published using this transformer. Custom transformations are ready by default. */
    default boolean isConfigured() {
        return true;
    }
}
