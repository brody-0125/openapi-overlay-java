package io.overlay12.springdoc;

import java.lang.reflect.Method;
import java.util.function.UnaryOperator;

import io.swagger.v3.oas.models.OpenAPI;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.aot.hint.ExecutableMode;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.util.ReflectionUtils;

/** Keeps the one incompatible method descriptor out of the shared bytecode. */
final class SpringdocJson {
    // Springdoc 3.2.1 changed the declared return type from Jackson 2 to Jackson 3.
    // Both can be on the classpath. Always use the provider's actual mapper, including its mixins.
    private static final Method JSON_MAPPER = jsonMapperMethod();

    private SpringdocJson() {}

    private static Method jsonMapperMethod() {
        try {
            return ObjectMapperProvider.class.getMethod("jsonMapper");
        } catch (NoSuchMethodException ex) {
            throw new IllegalStateException("Expected Springdoc 3.x ObjectMapperProvider.jsonMapper()", ex);
        }
    }

    static OpenAPI transform(ObjectMapperProvider provider, OpenAPI api, UnaryOperator<String> apply) {
        Object mapper = ReflectionUtils.invokeMethod(JSON_MAPPER, provider);
        if (mapper instanceof tools.jackson.databind.ObjectMapper modern) {
            return modern.readValue(apply.apply(modern.writeValueAsString(api)), OpenAPI.class);
        }
        return Jackson2.transform(mapper, api, apply);
    }

    // Do not load this class on Springdoc 3.2.1+ applications without Jackson 2.
    private static final class Jackson2 {
        static OpenAPI transform(Object mapper, OpenAPI api, UnaryOperator<String> apply) {
            if (!(mapper instanceof com.fasterxml.jackson.databind.ObjectMapper legacy)) {
                throw new IllegalStateException("Unsupported Springdoc ObjectMapper: " + mapper);
            }
            try {
                return legacy.readValue(apply.apply(legacy.writeValueAsString(api)), OpenAPI.class);
            } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                throw new IllegalStateException("Cannot convert the Springdoc OpenAPI document", ex);
            }
        }
    }

    static final class Hints implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            hints.reflection().registerMethod(JSON_MAPPER, ExecutableMode.INVOKE);
        }
    }
}
