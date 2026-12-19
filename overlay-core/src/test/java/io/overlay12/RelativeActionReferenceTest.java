package io.overlay12;

import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RelativeActionReferenceTest {
    private static final URI RETRIEVAL = URI.create("https://example.org/incoming/source.yaml");
    private final OverlayProcessor processor = new OverlayProcessor();
    private static String overlay(String ref) {
        return """
            overlay: 1.2.0
            $self: '../catalog/overlay.yaml?edition=1'
            info: {title: 'test', version: '1'}
            components:
              actions:
                'add/summary': {fields: {update: {summary: Ready}}}
            actions:
              - target: '$.info'
                $ref: '%s'
            """.formatted(ref);
    }

    @Test void relativeReferenceUsesEffectiveBase() {
        var input = Map.of(OverlayProcessor.DEFAULT_SOURCE, "{info: {title: Sample}}");
        var fragment = processor.apply(input, RETRIEVAL, overlay("#/components/actions/add~1summary"));
        var relative = processor.apply(input, RETRIEVAL,
            overlay("./overlay.yaml?edition=1#/components/actions/add~1summary"));
        assertEquals(fragment.json(), relative.json());
        assertEquals(fragment.reports(), relative.reports());
        assertTrue(relative.json().contains("Ready"));
    }

    @Test void requiresSameDocumentAndValidPointer() {
        for (var ref : new String[]{
            "./other.yaml?edition=1#/components/actions/add~1summary",
            "./overlay.yaml?edition=2#/components/actions/add~1summary",
            "https://example.org/catalog/overlay.yaml?edition=1#/components/actions/add~1summary",
            "./overlay.yaml?edition=1#/components/actions/add~2summary",
            "./overlay.yaml?edition=1#/components/actions/unknown"
        }) {
            assertThrows(IllegalArgumentException.class, () -> processor.compile(overlay(ref), RETRIEVAL), ref);
        }
    }
}
