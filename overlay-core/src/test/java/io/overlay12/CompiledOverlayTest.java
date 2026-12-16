package io.overlay12;

import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CompiledOverlayTest {
    @Test
    void compiledUpdatesAreIsolatedAcrossThreads() {
        var plan = new OverlayProcessor().compile("""
                overlay: 1.2.0
                info: {title: Example, version: '1'}
                $self: ./clinic.yaml
                extends: ../api.yaml
                actions:
                  - target: '$'
                    update: {group: {values: []}}
                  - target: $.group.values
                    copy: $.id
                """, URI.create("file:/overlays/catalog.yaml"));
        assertEquals(URI.create("file:/overlays/clinic.yaml"), plan.baseUri());
        var completed = new AtomicInteger();
        IntStream.range(0, 150).parallel().forEach(i -> {
            var result = plan.apply(URI.create("file:/api.yaml"), "{id: " + i + "}");
            assertEquals("{\"id\":" + i + ",\"group\":{\"values\":[" + i + "]}}", result.json());
            completed.incrementAndGet();
        });
        assertEquals(150, completed.get());
    }
}
