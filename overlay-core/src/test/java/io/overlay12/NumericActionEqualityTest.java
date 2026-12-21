package io.overlay12;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NumericActionEqualityTest {
    private final OverlayProcessor processor = new OverlayProcessor();

    @Test void rejectsNumericallyEqualWholeActionsInJsonAndYaml() {
        for (boolean json : List.of(true, false)) {
            for (var pair : List.of(
                    List.of("1", "1.0"),
                    List.of("1000", "1e3"),
                    List.of("0", "-0.0"),
                    List.of("{\"x\": [1, {\"y\": 2.00}, null], \"z\": true}",
                            "{\"z\": true, \"x\": [1.0, {\"y\": 2}, null]}"))) {
                var failure = assertThrows(IllegalArgumentException.class,
                        () -> apply(json, pair.get(0), pair.get(1)), pair.toString());
                assertEquals("actions[1]: Duplicate action", failure.getMessage());
            }
        }
    }

    @Test void preservesDistinctValuesArrayOrderAndNumberRepresentations() {
        for (boolean json : List.of(true, false)) {
            var result = apply(json,
                    "{\"list\": [9007199254740992, 9007199254740993.00]}",
                    "{\"list\": [9007199254740993.00, 9007199254740992]}");
            assertEquals(Documents.read("""
                    {"values": [{"list": [9007199254740992, 9007199254740993.00]},
                                {"list": [9007199254740993.00, 9007199254740992]}]}
                    """), Documents.read(result.json()));
            assertEquals(List.of(0, 1), result.reports().stream().map(OverlayResult.Report::index).toList());
            assertEquals(Documents.read("""
                    {"values": [9007199254740992, 9007199254740993.00]}
                    """), Documents.read(apply(json, "9007199254740992", "9007199254740993.00").json()));
        }
    }

    private OverlayResult apply(boolean json, String first, String second) {
        var overlay = json ? """
                {"overlay":"1.2.0","info":{"title":"Test","version":"1"},"actions":[
                  {"target":"$.values","update":%s},{"target":"$.values","update":%s}]}
                """.formatted(first, second) : """
                overlay: 1.2.0
                info: {title: Test, version: '1'}
                actions:
                  - {target: '$.values', update: %s}
                  - {target: '$.values', update: %s}
                """.formatted(first, second);
        return processor.apply("{\"values\":[]}", overlay);
    }
}
