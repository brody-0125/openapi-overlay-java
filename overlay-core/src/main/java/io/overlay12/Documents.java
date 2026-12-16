package io.overlay12;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

final class Documents {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    private static final YAMLMapper YAML = YAMLMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private Documents() {}

    static Map<String, Object> read(String input) {
        // Parse real JSON directly, including surrogate pairs, exponents and large numbers.
        // A YAML flow mapping may also start with '{', so retry it as YAML on a syntax error.
        if (input.stripLeading().startsWith("{")) {
            try {
                return object(JSON.readValue(input, Object.class), "document");
            } catch (JacksonException ignored) {
                // The YAML reader also enforces duplicate-key and trailing-document checks.
            }
        }
        try {
            return object(YAML.readValue(input, Object.class), "document");
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Invalid JSON/YAML: " + e.getOriginalMessage(), e);
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value, String key) {
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException(key + " must be an object");
        }
        return (Map<String, Object>) value;
    }

    static String write(Object doc, boolean yaml) {
        try {
            return (yaml ? YAML : JSON).writeValueAsString(doc);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Cannot serialize document", e);
        }
    }

    static Object cloneValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            var result = new LinkedHashMap<String, Object>();
            map.forEach((k, v) -> result.put((String) k, cloneValue(v)));
            return result;
        }
        if (value instanceof List<?> list) {
            var result = new ArrayList<>();
            list.forEach(item -> result.add(cloneValue(item)));
            return result;
        }
        return value;
    }
}
