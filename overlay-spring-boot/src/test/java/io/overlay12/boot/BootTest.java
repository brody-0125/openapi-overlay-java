package io.overlay12.boot;

import io.overlay12.OverlayProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class BootTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(OverlayAutoConfiguration.class));

    @Test void standalone() {
        runner.withPropertyValues("openapi.overlay.locations=classpath:first.yaml,classpath:second.yaml")
            .run(ctx -> {
                assertThat(ctx).hasSingleBean(OverlayProcessor.class);
                assertThat(ctx.getBean(OverlayPipeline.class).apply("{}")).isEqualTo("{\"k\":2}");
            });
    }

    @Test void strict() {
        runner.withPropertyValues("openapi.overlay.locations=classpath:second.yaml",
            "openapi.overlay.fail-on-unmatched-target=true").run(ctx ->
            assertThatThrownBy(() -> ctx.getBean(OverlayPipeline.class).apply("{}"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("$.k"));
    }
}
