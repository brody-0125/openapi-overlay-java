package io.overlay12;

import java.net.URI;
import java.util.Map;

/** A validated overlay. Each call creates a private document tree and independent action reports. */
public final class CompiledOverlay {
    private final OverlayPlan plan;

    CompiledOverlay(OverlayPlan plan) {
        this.plan = plan;
    }

    /** Effective base URI after resolving the overlay's optional $self. */
    public URI baseUri() {
        return plan.base();
    }

    public OverlayResult apply(URI documentUri, String document) {
        return apply(Map.of(documentUri, document));
    }

    public OverlayResult apply(Map<URI, String> documents) {
        return OverlayProcessor.transform(documents, plan);
    }
}
