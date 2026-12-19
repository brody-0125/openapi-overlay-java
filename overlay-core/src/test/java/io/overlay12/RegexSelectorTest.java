package io.overlay12;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RegexSelectorTest {
    private static final String SOURCE =
        "{\"openapi\":\"3.2.0\",\"info\":{\"title\":\"Test\",\"version\":\"1\"},"
        + "\"tags\":[{\"name\":\"[\"},{\"name\":\"a\"},{\"name\":\"x\"}]}";
    private final OverlayProcessor processor = new OverlayProcessor();

    @Test void unescapedOpeningBracketMatchesNothing() {
        for (var function : List.of("match", "search")) {
            var result = apply(function, "[[a]");
            assertEquals(0, result.reports().get(0).matches(), function);
            assertEquals(Documents.read(SOURCE), Documents.read(result.json()), function);
        }
    }

    @Test void escapedBracketAndOrdinaryRangeStillMatch() {
        for (var function : List.of("match", "search")) {
            var escaped = apply(function, "[\\\\[a]");
            assertEquals(2, escaped.reports().get(0).matches(), function);
            assertEquals(List.of(Map.of("name", "x")), Documents.read(escaped.json()).get("tags"));
            var range = apply(function, "[a-z]");
            assertEquals(2, range.reports().get(0).matches(), function);
            assertEquals(List.of(Map.of("name", "[")), Documents.read(range.json()).get("tags"));
        }
    }

    private OverlayResult apply(String function, String pattern) {
        return processor.apply(SOURCE, """
            overlay: 1.2.0
            info: {title: 'regex selectors', version: '1'}
            actions:
              - target: '$.tags[?%s(@.name, "%s")]'
                remove: true
            """.formatted(function, pattern));
    }
}
