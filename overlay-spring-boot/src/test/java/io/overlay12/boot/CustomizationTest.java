package io.overlay12.boot;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import io.overlay12.OverlayProcessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomizationTest {
    private static final String OVERLAY = """
            overlay: 1.2.0
            info: {title: PetClinic, version: '1'}
            actions:
              - {target: '$', update: {x-domain: clinic}}
            """;
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OverlayAutoConfiguration.class));

    @Test
    void withoutCoreBacksOff() {
        runner.withClassLoader(new FilteredClassLoader(OverlayProcessor.class)).run(ctx ->
                assertThat(ctx).hasNotFailed().doesNotHaveBean("overlayPipeline"));
    }

    @Test
    void disabledDoesNotReadResources() {
        runner.withPropertyValues("openapi.overlay.enabled=false",
                        "openapi.overlay.locations=classpath:missing.yaml")
                .run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean(OverlayProcessor.class)
                        .doesNotHaveBean(OverlayPipeline.class).doesNotHaveBean(OverlaySourceLoader.class));
    }

    @Test
    void customStoreIsCalledOnlyOnce() {
        AtomicInteger reads = new AtomicInteger();
        OverlaySourceLoader loader = location -> {
            reads.incrementAndGet();
            return new OverlaySourceLoader.Source(URI.create(location),
                    OVERLAY + "extends: ../api.yaml\n");
        };
        runner.withBean(OverlaySourceLoader.class, () -> loader)
                .withPropertyValues("openapi.overlay.locations=registry:/overlays/catalog.yaml",
                        "openapi.overlay.document-uri=registry:/api.yaml")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OverlaySourceLoader.class);
                    var pipeline = ctx.getBean(OverlayPipeline.class);
                    assertThat(pipeline.apply("{}")).isEqualTo("{\"x-domain\":\"clinic\"}");
                    assertThat(pipeline.apply("{n: 2}")).isEqualTo("{\"n\":2,\"x-domain\":\"clinic\"}");
                    assertThat(reads).hasValue(1);
                });
    }

    @Test
    void fileResourceWithSpaces(@TempDir Path directory) throws IOException {
        Path file = Files.writeString(directory.resolve("test file.yaml"), OVERLAY);
        runner.withPropertyValues("openapi.overlay.locations=" + file.toUri()).run(ctx -> {
            var pipeline = ctx.getBean(OverlayPipeline.class);
            assertThat(pipeline.apply("{}")).contains("x-domain");
        });
    }

    @Test
    void replacementTransformerPreventsDefaultPipelineFromLoading() {
        runner.withBean(OverlayDocumentTransformer.class, () -> input -> "custom")
                .withPropertyValues("openapi.overlay.locations=classpath:would-fail.yaml")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed().doesNotHaveBean(OverlayPipeline.class);
                    assertThat(ctx.getBean(OverlayDocumentTransformer.class).apply("{}")).isEqualTo("custom");
                });
    }

    @Test
    void noLocationsLeavesOriginalBytesUnchanged() {
        runner.run(ctx -> {
            var pipeline = ctx.getBean(OverlayPipeline.class);
            assertThat(pipeline.isConfigured()).isFalse();
            assertThat(pipeline.apply("info: {}\n")).isEqualTo("info: {}\n");
        });
    }

    @Test
    void missingResourceNamesItsPropertyAndFile() {
        runner.withPropertyValues("openapi.overlay.locations=classpath:missing.yaml")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("openapi.overlay.locations")
                        .hasStackTraceContaining("missing.yaml"));
    }

    @Test
    void invalidSelectorProvidesTheLocationAndAction() {
        runner.withBean(OverlaySourceLoader.class, () -> location ->
                        new OverlaySourceLoader.Source(URI.create(location), OVERLAY.replace("'$'", "'$['")))
                .withPropertyValues("openapi.overlay.locations=store:/bad.yaml")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("store:/bad.yaml")
                        .hasStackTraceContaining("actions[0]"));
    }

    @Test
    void documentUriIsCheckedDuringBinding() {
        runner.withPropertyValues("openapi.overlay.document-uri=api.yaml")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("document-uri must be absolute"));
    }

    @Test
    void unmatchedIsReportableOrStrict() {
        var input = runner.withPropertyValues("openapi.overlay.locations=classpath:second.yaml");
        input.run(ctx -> assertThat(ctx.getBean(OverlayPipeline.class).applyWithReport("{}")
                .stages().get(0).unmatched()).hasSize(1));
        input.withPropertyValues("openapi.overlay.fail-on-unmatched-target=true").run(ctx ->
                assertThatThrownBy(() -> ctx.getBean(OverlayPipeline.class).apply("{}"))
                        .hasMessageContaining("second.yaml").hasMessageContaining("actions[0]").hasMessageContaining("$.k"));
    }
}
