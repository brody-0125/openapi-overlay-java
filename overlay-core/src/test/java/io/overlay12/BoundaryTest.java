package io.overlay12;

import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BoundaryTest {
    private final OverlayProcessor engine = new OverlayProcessor();
    private final String header = "overlay: 1.2.3\ninfo: {title: 'catalog', version: '1'}\n";

    @Test void rfc3986Examples() {
        URI base = URI.create("http://a/b/c/d;p?q");
        Map.ofEntries(Map.entry("g","/b/c/g"), Map.entry("./g","/b/c/g"), Map.entry("?y","/b/c/d;p?y"),
            Map.entry("","/b/c/d;p?q"), Map.entry(".","/b/c/"), Map.entry("..","/b/"),
            Map.entry("../..","/"), Map.entry("../../../g","/g"), Map.entry("g/./h","/b/c/g/h"),
            Map.entry("g/../h","/b/c/h"), Map.entry("g?y/../x","/b/c/g?y/../x"),
            Map.entry("/./g","/g"), Map.entry("/../g","/g")).forEach((ref,expected) ->
                assertEquals("http://a" + expected, DocumentUris.resolve(base,ref).toASCIIString()));
    }

    @Test void invalidMetadata() {
        for (String more : new String[]{"$self: 'a#'","extends: 'https://host/api#frag'",
                "x-meta: 1\nx-meta: 2","Info: 3","components: {actions: {bad: {fields: {target: '$'}}}}"})
            assertThrows(IllegalArgumentException.class, () ->
                engine.validate(header+more+"\nactions: [{target: '$'}]",OverlayProcessor.DEFAULT_OVERLAY),more);
    }

    @Test void escapedKeysAndNull() {
        var out = engine.apply("{\"a/b~+\": null}", header + """
            components:
              actions:
                'set me': {fields: {update: 'changed'}}
            actions:
              - target: "$['a/b~+']"
                $ref: '#/components/actions/set%20me'
            """);
        assertEquals("{\"a/b~+\":\"changed\"}",out.json());
    }

    @Test void removePrecedenceAndEmptySelection() {
        var out = engine.apply("{a: 1, b: 2}",header + """
            actions:
              - {target: '$.a', remove: true, copy: '$.missing', update: 3}
              - {target: '$.a', copy: '$.missing'}
              - {target: '$.b', copy: '$.missing', update: 3}
            """);
        assertEquals("{\"b\":2}",out.json());
        assertEquals(1,out.unmatched().size());
    }

    @Test void copyFromOwnSubtree() {
        var out = engine.apply("{a: {tags: [a], b: {tags: [b]}}}",header + """
            actions:
              - {target: '$.a', copy: '$.a.b'}
              - {target: '$.a.b.tags', update: c}
            """);
        assertEquals(Documents.read("{a: {tags: [a,b], b: {tags: [b,c]}}}"), Documents.read(out.json()));
    }

    @Test void exactNumbersAndStrings() {
        var out = engine.apply("{items: [{price: 0.01}], enabled: on}",header + """
            actions:
              - {target: '$.items[?@.price == 1e-2]', update: {ok: true}}
            """);
        assertEquals(Documents.read("{items: [{price: 0.01, ok: true}], enabled: 'on'}"), Documents.read(out.json()));
    }

    @Test void rejectAmbiguousTargets() {
        var sources = Map.of(URI.create("file:/x"),"{}",URI.create("file:/y"),"{}");
        assertThrows(IllegalArgumentException.class, () -> engine.apply(sources,OverlayProcessor.DEFAULT_OVERLAY,
            header + "actions: [{target: '$'}]"));
    }

    @Test void disallowFragmentsEvenAfterAQuery() {
        assertThrows(IllegalArgumentException.class, () -> engine.compile(
                header + "actions: [{target: '$'}]", URI.create("https://example.org/overlay?q=1#section")));
    }

    @Test void invalidReusableSelectorNamesItsSource() {
        var error = assertThrows(IllegalArgumentException.class, () -> engine.compile(header + """
                components:
                  actions:
                    bad: {fields: {copy: '$['}}
                actions: [{target: '$'}]
                """, OverlayProcessor.DEFAULT_OVERLAY));
        assertTrue(error.getMessage().contains("components.actions[bad].fields"));
    }

    @Test void jsonNumbersAndUnicodeSurviveAllFourInputCombinations() {
        var source = "{\"label\":\"\\ud83d\\udc3e\",\"number\":12345678901234567890.123456789}";
        var json = """
                {"overlay":"1.2.0","info":{"title":"test","version":"1"},
                 "actions":[{"target":"$","update":{"ok":true}}]}
                """;
        var yaml = header + "actions: [{target: '$', update: {ok: true}}]";
        for (var input : new String[]{source, "label: '🐾'\nnumber: 12345678901234567890.123456789\n"}) {
            for (var overlay : new String[]{json, yaml}) {
                var result = engine.apply(input, overlay);
                assertEquals(Documents.read(source.replace("}", ",\"ok\":true}")), Documents.read(result.json()));
                assertEquals(Documents.read(result.json()), Documents.read(result.yaml()));
            }
        }
    }
}
