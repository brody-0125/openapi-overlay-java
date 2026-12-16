package io.overlay12.springdoc;

import io.overlay12.boot.OverlayDocumentTransformer;
import io.swagger.v3.oas.models.OpenAPI;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.beans.BeanUtils;

/**
 * Factory for group-scoped customizers. The factory itself is deliberately not a global customizer.
 * Applications can attach the returned customizer to an existing GroupedOpenApi builder.
 */
public final class SpringdocOverlay {
    private final OverlayDocumentTransformer transformer;
    private final ObjectMapperProvider mappers;

    public SpringdocOverlay(OverlayDocumentTransformer transformer, ObjectMapperProvider mappers) {
        this.transformer = transformer;
        this.mappers = mappers;
    }

    /** Apply to a private copy. A failed transformation leaves the input untouched. */
    public OpenAPI transform(OpenAPI input) {
        return SpringdocJson.transform(mappers, input, transformer::apply);
    }

    public OpenApiCustomizer customizer() {
        if (!transformer.isConfigured()) {
            throw new IllegalStateException("Configure openapi.overlay.locations before enabling a Springdoc overlay group");
        }
        return api -> BeanUtils.copyProperties(transform(api), api);
    }
}
