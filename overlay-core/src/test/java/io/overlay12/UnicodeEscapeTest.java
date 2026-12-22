package io.overlay12;

import io.overlay12.internal.jsonpath.JsonPath;
import io.overlay12.internal.jsonpath.JsonPathException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UnicodeEscapeTest {
    private static final String SOURCE = "{a: 1, é: 2, '🐾': 3, items: [{name: 'a'}]}";
    private final OverlayProcessor processor = new OverlayProcessor();

    @Test void malformedHexInTargetUsesTheExistingSyntaxError() {
        var asciiError = assertThrows(IllegalArgumentException.class,
            () -> apply("$['" + escape("00g1") + "']"));
        for (var target : List.of(
                "$['" + escape("00６1") + "']",
                "$['" + escape("00Ｅ9") + "']",
                "$.items[?@.name == '" + escape("00６1") + "'].name")) {
            var error = assertThrows(IllegalArgumentException.class, () -> apply(target), target);
            assertEquals(asciiError.getCause().getClass(), error.getCause().getClass(), target);
        }
    }

    @Test void asciiEscapesAndLiteralUnicodeNamesStillMatch() {
        for (var target : List.of(
                "$['" + escape("0061") + "']", "$['" + escape("00e9") + "']",
                "$['" + escape("00E9") + "']", "$['" + escape("D83D") + escape("DC3E") + "']",
                "$['🐾']", "$.items[?@.name == '" + escape("0061") + "'].name")) {
            assertEquals(1, apply(target).reports().get(0).matches(), target);
        }
    }

    @Test void isolatedRawSurrogatesAreInvalidInBothQuoteStyles() {
        for (var quote : List.of("'", "\"")) {
            for (char surrogate : new char[] {(char) 0xD800, (char) 0xDC00}) {
                String literal = quote + surrogate + quote;
                assertThrows(JsonPathException.class, () -> JsonPath.parse("$[" + literal + "]"));
                assertThrows(JsonPathException.class, () -> JsonPath.parse("$[?@.name == " + literal + "]"));
            }
        }
    }

    @Test void rawAndEscapedSurrogatePairsMatchInBothQuoteStyles() {
        var name = new String(Character.toChars(0x1F43E));
        for (var quote : List.of("'", "\"")) {
            for (var spelling : List.of(name, escape("D83D") + escape("DC3E"))) {
                String literal = quote + spelling + quote;
                assertEquals(List.of(7), JsonPath.parse("$[" + literal + "]").query(Map.of(name, 7)));
                var row = Map.of("name", name);
                assertEquals(List.of(row), JsonPath.parse("$[?@.name == " + literal + "]").query(List.of(row)));
            }
        }
    }

    @Test void jsonOverlayRejectsLoneSurrogatesDecodedIntoItsQuery() {
        for (var code : List.of("D800", "DC00")) {
            assertThrows(IllegalArgumentException.class,
                () -> processor.compile(jsonOverlay(escape(code)), OverlayProcessor.DEFAULT_OVERLAY));
            assertThrows(IllegalArgumentException.class,
                () -> processor.compile(jsonOverlay("\\" + escape(code)), OverlayProcessor.DEFAULT_OVERLAY));
        }
        var compiled = processor.compile(jsonOverlay(escape("D83D") + escape("DC3E")),
            OverlayProcessor.DEFAULT_OVERLAY);
        assertEquals(1, compiled.apply(OverlayProcessor.DEFAULT_SOURCE, SOURCE).reports().get(0).matches());
    }

    private static String jsonOverlay(String encodedName) {
        return """
            {"overlay":"1.2.0","info":{"title":"Unicode selectors","version":"1"},
             "actions":[{"target":"$['%s']","update":"changed"}]}
            """.formatted(encodedName);
    }

    private static String escape(String hex) {
        return "\\" + "u" + hex;
    }

    private OverlayResult apply(String target) {
        return processor.apply(SOURCE, """
            overlay: 1.2.0
            info: {title: 'unicode selectors', version: '1'}
            actions:
              - target: >-
                  %s
                update: changed
            """.formatted(target));
    }
}
