package io.overlay12;

import java.util.List;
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
