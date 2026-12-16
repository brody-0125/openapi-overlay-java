package io.overlay12.boot;

import java.io.IOException;
import java.net.URI;
import java.util.Objects;

/**
 * Resolves a configured location at application startup. Override this bean to use a custom store
 * while keeping Overlay parsing, action ordering, reporting and strict mode.
 */
@FunctionalInterface
public interface OverlaySourceLoader {

    Source load(String location) throws IOException;

    /** An absolute document identity plus the actual JSON or YAML text. */
    record Source(URI retrievalUri, String content) {
        public Source {
            Objects.requireNonNull(content, "content");
            if (retrievalUri == null || !retrievalUri.isAbsolute() || retrievalUri.getRawFragment() != null) {
                throw new IllegalArgumentException("Source retrieval URI must be absolute and fragment-free");
            }
        }
    }
}
