package example.standalone;

import io.overlay12.boot.OverlayPipeline;
import io.overlay12.boot.OverlaySourceLoader;
import org.junit.jupiter.api.Test;

import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

class StarterConsumerTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class App {}

    @Test
    void starterLoadsFromImportsWithoutSpringdocOrWeb() {
        assertThat(SpringBootVersion.getVersion()).isEqualTo(System.getProperty("expected.boot"));
        for (var type : new String[]{"org.springdoc.core.models.GroupedOpenApi",
                "io.overlay12.catalog.ApiCatalog", "org.springframework.web.bind.annotation.RestController",
                "org.springframework.web.servlet.DispatcherServlet", "org.springframework.web.reactive.DispatcherHandler",
                "com.fasterxml.jackson.databind.ObjectMapper"}) {
            assertThat(ClassUtils.isPresent(type, getClass().getClassLoader())).as(type).isFalse();
        }
        new ApplicationContextRunner().withUserConfiguration(App.class)
                .withPropertyValues("openapi.overlay.locations=classpath:standalone.yaml")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OverlaySourceLoader.class);
                    assertThat(ctx.getBean(OverlayPipeline.class).apply("{}")).isEqualTo("{\"x-ready\":true}");
                });
    }
}
