package io.overlay12;

import java.net.URI;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OverlayTest {
    final OverlayProcessor engine = new OverlayProcessor();
    final String header = "overlay: 1.2.0\ninfo: {title: Test, version: '1'}\n";
    OverlayResult apply(String input, String actions) {
        return engine.apply(input, header + "actions:\n" + actions);
    }

    @Test void catalog() {
        var out = engine.apply("""
            paths:
              /orders:
                post: {operationId: create}
                get: {operationId: read}
            """,header + """
            components:
              actions:
                a/b~c:
                  fields: {description: default, update: {x-catalog: {domain: commerce}}}
            actions:
              - target: "$.paths.*[?@.operationId == 'create']"
                $ref: '#/components/actions/a~1b~0c'
                description: overridden
              - target: $.missing
                remove: true
            """);
        assertEquals("overridden",out.reports().get(0).description());
        assertEquals(1,out.unmatched().size());
        assertEquals(Documents.read("{paths: {/orders: {post: {operationId: create, x-catalog: {domain: commerce}}, get: {operationId: read}}}}"), Documents.read(out.yaml()));
    }

    @Test void identityAndQuery() {
        var source = URI.create("file:///tmp/spec.json");
        var relative = URI.create("https://test.org/dir/input.yaml");
        var candidates = Map.of(source,"{$self: 'https://test.org/api?version=1'}",relative,"{}");
        var out = engine.apply(candidates,relative,header + """
            $self: ../api
            extends: '?version=1'
            actions: [{target: '$', update: {title: abc}}]
            """);
        assertEquals(source,out.documentUri());
        assertEquals("https://test.org/api",out.overlayUri().toString());
        assertThrows(IllegalArgumentException.class, () -> engine.apply(candidates,relative,
            header + "extends: nowhere\nactions: [{target: '$'}]"));
    }

    @Test void arraysAndCopySnapshot() {
        var out = apply("{a: [0,1,2,3,4], b: []}","""
            - {target: '$.a[0,3,1]', remove: true}
            - {target: '$.b', copy: '$.a'}
            - {target: '$.a', update: {z: 1}}
            - {target: '$.b', update: null}
            - {target: '$.a[1]', copy: '$.b[0]'}
            """);
        assertEquals(Documents.read("{a: [2,2,{z: 1}], b: [2,4,null]}"),Documents.read(out.json()));
    }

    @Test void typeChecks() {
        for (String action : List.of("target: '$.*', update: 2","target: '$.o', update: {a: false}",
                "target: '$.p', copy: '$.*'","target: '$.p', copy: '$.absent'",
                "target: '$.p', update: []","target: '$', remove: true",
                "target: '$', $ref: '#/components/actions/missing'"))
            assertThrows(IllegalArgumentException.class, () ->
                apply("{p: 1, o: {a: []}}","- {"+action+"}"),action);
    }

    @Test void jsonOverlayAndScalars() {
        var overlay = Documents.write(Documents.read(header + """
            actions:
              - {target: '$.items[*]', update: null}
              - {target: '$.name', update: false}
              - {target: '$.name', remove: true, update: 5}
              - {target: '$.items', update: [1,2]}
            """),false);
        for (String spec : List.of("{items: [false,2,null], name: x}",
            "{\"items\":[false,2,null],\"name\":\"x\"}"))
            assertEquals("{\"items\":[null,null,null,1,2]}",engine.apply(spec,overlay).json());
    }

    @Test void noAliasing() {
        var out = apply("{a: {}, b: {}}","""
            - {target: '$.*', update: {nested: {tags: [one]}}}
            - {target: '$.a', update: {nested: {tags: [two]}}}
            """);
        assertEquals(Documents.read("{a: {nested: {tags: [one,two]}}, b: {nested: {tags: [one]}}}"), Documents.read(out.json()));
    }
}
