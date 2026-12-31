package io.overlay12;

import io.overlay12.internal.jsonpath.JsonPath;
import io.overlay12.internal.jsonpath.JsonPathException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FunctionArgumentTest {
    private final OverlayProcessor processor = new OverlayProcessor();
    private static final String INFO = """
        {"overlay":"1.2.0","info":{"title":"Probe","version":"1"},
        """;

    @Test void truncatedArgumentsHaveAnEndPosition() {
        for (String selector : List.of("$[?length(", "$[?count(", "$[?match(@.x,", "$[?search(@.x,   ")) {
            var error = assertThrows(JsonPathException.class, () -> JsonPath.parse(selector), selector);
            assertEquals(selector.length(), error.position());
            assertTrue(error.getMessage().contains("expected function argument"));
        }
    }

    @Test void validationPreservesTheActionLocationAndParserCause() {
        String selector = "$[?match(@.x,  ";
        check(selector, "actions[0]", """
            "actions":[{"target":"%s","remove":true}]}
            """);
        check(selector, "actions[0]", """
            "actions":[{"target":"$.title","copy":"%s"}]}
            """);
        check(selector, "components.actions[sample].fields", """
            "components":{"actions":{"sample":{"fields":{"copy":"%s"}}}},
            "actions":[{"target":"$.title","$ref":"#/components/actions/sample"}]}
            """);
    }

    private void check(String selector, String location, String body) {
        var error = assertThrows(IllegalArgumentException.class,
            () -> processor.validate(INFO + body.formatted(selector), OverlayProcessor.DEFAULT_OVERLAY));
        assertTrue(error.getMessage().startsWith(location + ":"));
        assertEquals(selector.length(), assertInstanceOf(JsonPathException.class, error.getCause()).position());
    }

    @Test void completeCallsKeepTheirArityAndTypeChecks() {
        assertDoesNotThrow(() -> JsonPath.parse("$[?length(@.x) > 1]"));
        assertThrows(JsonPathException.class, () -> JsonPath.parse("$[?length()]"));
        assertThrows(JsonPathException.class, () -> JsonPath.parse("$[?count('x') > 0]"));
    }
}
