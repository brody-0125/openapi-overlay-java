package io.overlay12;

import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import io.overlay12.internal.jsonpath.*;
import org.junit.jupiter.api.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

class ComplianceTest {
    private final OverlayProcessor processor = new OverlayProcessor();
    private static final Path FIXTURES = Path.of("src/test/resources");

    @TestFactory Stream<DynamicTest> overlayCases() throws Exception {
        try (var paths = Files.walk(FIXTURES.resolve("cases"))) {
            return paths.filter(Files::isRegularFile).toList().stream().map(path ->
                dynamicTest(path.getFileName().toString(), () -> {
                    var text = Files.readString(path);
                    if (path.getParent().endsWith("fail")) {
                        assertThrows(IllegalArgumentException.class, () -> processor.validate(text,path.toUri()));
                    } else if (path.endsWith("actions-traits-example.yaml")) {
                        // The upstream schema fixture uses an invalid RFC 9535 shorthand with hyphens.
                        assertThrows(IllegalArgumentException.class, () -> processor.validate(text,path.toUri()));
                        processor.validate(text.replace("@.x-oai-traits","@['x-oai-traits']"),path.toUri());
                    } else processor.validate(text,path.toUri());
                }));
        }
    }

    @TestFactory Stream<DynamicTest> transformations() throws Exception {
        try (var paths = Files.list(FIXTURES.resolve("sets"))) {
            return paths.filter(Files::isDirectory).toList().stream().map(dir ->
                dynamicTest(dir.getFileName().toString(), () -> {
                    String overlay = Files.readString(dir.resolve("overlay.yaml"))
                        .replaceFirst("overlay: '?1[.][01][.]0'?","overlay: 1.2.0");
                    String input = Files.readString(dir.resolve("openapi.yaml"));
                    String expected = Files.readString(dir.resolve("output.yaml"));
                    var result = processor.apply(Map.of(URI.create("memory:/openapi-with-servers.yaml"),input),
                        OverlayProcessor.DEFAULT_OVERLAY,overlay);
                    assertEquals(Documents.read(expected),Documents.read(result.json()));
                }));
        }
    }

    @TestFactory List<DynamicTest> jsonPathCts() throws Exception {
        var mapper = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
        var tests = mapper.readTree(FIXTURES.resolve("cts.json").toFile()).get("tests");
        var cases = new ArrayList<DynamicTest>();
        for (var test : tests) cases.add(dynamicTest(test.get("name").asString(), () -> {
            var expression = test.get("selector").asString();
            if (test.path("invalid_selector").asBoolean()) {
                assertThrows(JsonPathException.class, () -> JsonPath.parse(expression));
                return;
            }
            var nodes = JsonPath.parse(expression).queryNodes(mapper.convertValue(test.get("document"),Object.class));
            JsonNode values = mapper.valueToTree(nodes.stream().map(m -> m.value).toList());
            JsonNode paths = mapper.valueToTree(nodes.stream().map(m -> m.path).toList());
            if (test.has("result")) {
                assertEquals(test.get("result"),values);
                if (test.has("result_paths")) assertEquals(test.get("result_paths"),paths);
            } else {
                for (int i=0; i<test.get("results").size(); i++)
                    if (values.equals(test.get("results").get(i)) &&
                        (!test.has("results_paths") || paths.equals(test.get("results_paths").get(i)))) return;
                fail("Unexpected matches: " + paths);
            }
        }));
        return cases;
    }
}

