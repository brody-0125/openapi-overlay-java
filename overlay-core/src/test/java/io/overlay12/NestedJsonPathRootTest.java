package io.overlay12;

import io.overlay12.internal.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NestedJsonPathRootTest {
    private static final String QUERY = "$.items[?@.children[?@.x == $.limit]]";
    private static final List<String> FIRST = List.of("$['items'][0]");

    private static List<String> paths(String query, Object input) {
        return JsonPath.parse(query).queryNodes(input).stream().map(m -> m.path).toList();
    }

    @Test void absoluteQueriesUseDocumentRoot() {
        var match = Map.of("x", 7, "children", List.of(Map.of("x", 7)));
        var miss = Map.of("x", 8, "children", List.of(Map.of("x", 8)));
        assertEquals(FIRST, paths(QUERY, Map.of("limit", 7, "items", List.of(match))));
        assertEquals(List.of(), paths(QUERY, Map.of("limit", 7, "items", List.of(miss))));
        assertEquals(List.of(), paths(QUERY, Map.of("limit", 7, "items", List.of(
            Map.of("limit", 8, "children", List.of(Map.of("x", 8)))))));
        assertEquals(FIRST, paths(QUERY, Map.of("limit", 7, "items", List.of(
            Map.of("limit", 8, "children", List.of(Map.of("x", 7)))))));
        assertEquals(FIRST, paths("$.items[?@.x == $.limit]", Map.of("limit", 7, "items", List.of(match, miss))));
        assertEquals(FIRST, paths("$.items[?@.children[?@.x == 7]]", Map.of("limit", 7, "items", List.of(match, miss))));
    }

    @Test void currentNodeRemainsScopedAtAdditionalDepth() {
        var doc = Map.of("limit", 7, "items", List.of(
            Map.of("limit", 8, "groups", List.of(Map.of("limit", 9, "children", List.of(Map.of("x", 7))))),
            Map.of("limit", 7, "groups", List.of(Map.of("limit", 9, "children", List.of(Map.of("x", 9)))))
        ));
        assertEquals(FIRST, paths("$.items[?@.groups[?@.children[?@.x == $.limit]]]", doc));
    }

    @Test void overlayUpdateTargetsOnlyTheRootMatch() {
        var result = new OverlayProcessor().apply("""
            {"limit":7,"items":[
              {"limit":8,"children":[{"x":7}]},
              {"limit":8,"children":[{"x":8}]}
            ]}
            """, """
            overlay: 1.2.0
            info: {title: Test, version: '1'}
            actions:
              - target: '$.items[?@.children[?@.x == $.limit]]'
                update: {selected: true}
            """);
        assertEquals(Documents.read("""
            {"limit":7,"items":[
              {"limit":8,"children":[{"x":7}],"selected":true},
              {"limit":8,"children":[{"x":8}]}
            ]}
            """), Documents.read(result.json()));
    }
}
