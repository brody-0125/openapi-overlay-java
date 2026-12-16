package io.overlay12.springdoc;

import io.overlay12.boot.OverlayAutoConfiguration;
import io.overlay12.boot.OverlayDocumentTransformer;
import io.overlay12.boot.OverlayPipeline;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpringdocConfigurationTest {
    private final WebApplicationContextRunner base = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OverlayAutoConfiguration.class, OverlaySpringdocConfiguration.class));
    private final WebApplicationContextRunner runner = base.withBean(ObjectMapperProvider.class,
            () -> new ObjectMapperProvider(new SpringDocConfigProperties()));

    @Test
    void missingSpringdocBacksOff() {
        base.withClassLoader(new FilteredClassLoader("org.springdoc")).run(ctx ->
                assertThat(ctx).hasNotFailed().doesNotHaveBean("overlayApiGroup").doesNotHaveBean("springdocOverlay"));
    }

    @Test
    void disabledOrNoApiDocsDoesNotPublish() {
        for (String disabled : new String[]{"springdoc.api-docs.enabled=false", "openapi.overlay.enabled=false"}) {
            base.withPropertyValues(disabled, "openapi.overlay.springdoc.enabled=true").run(ctx ->
                    assertThat(ctx).hasNotFailed().doesNotHaveBean(SpringdocOverlay.class)
                            .doesNotHaveBean("overlayApiGroup"));
        }
    }

    @Test
    void factoryDoesNotRegisterAnUnrequestedGroupOrGlobalCustomizer() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(SpringdocOverlay.class)
                .doesNotHaveBean(GroupedOpenApi.class).doesNotHaveBean(OpenApiCustomizer.class));
    }

    @Test
    void explicitEmptyGroupReportsTheMissingConfiguration() {
        runner.withPropertyValues("openapi.overlay.springdoc.enabled=true")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("openapi.overlay.locations"));
    }

    @Test
    void customGroupBeanWinsByName() {
        var supplied = GroupedOpenApi.builder().group("team").pathsToMatch("/owners/**").build();
        runner.withPropertyValues("openapi.overlay.springdoc.enabled=true")
                .withBean("overlayApiGroup", GroupedOpenApi.class, () -> supplied)
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(GroupedOpenApi.class);
                    assertThat(ctx.getBean(GroupedOpenApi.class)).isSameAs(supplied);
                });
    }

    @Test
    void invalidGroupIsRejected() {
        runner.withPropertyValues("openapi.overlay.springdoc.group=bad/name")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("springdoc.group"));
    }

    @Test
    void customTransformerNeedsNoOverlayResource() {
        runner.withBean(OverlayDocumentTransformer.class, () -> doc -> doc.replace("Before", "After"))
                .withPropertyValues("openapi.overlay.springdoc.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean(OverlayPipeline.class);
                    var source = new OpenAPI().info(new Info().title("Before"));
                    var transformed = ctx.getBean(SpringdocOverlay.class).transform(source);
                    assertThat(transformed.getInfo().getTitle()).isEqualTo("After");
                    assertThat(source.getInfo().getTitle()).isEqualTo("Before");
                });
    }

    @Test
    void failedTransformDoesNotPartiallyUpdateTheModel() {
        runner.withBean(OverlayDocumentTransformer.class, () -> doc -> {
            throw new IllegalStateException("cannot enrich");
        }).run(ctx -> {
            var source = new OpenAPI().info(new Info().title("Before"));
            var customizer = ctx.getBean(SpringdocOverlay.class).customizer();
            assertThatThrownBy(() -> customizer.customise(source)).hasMessage("cannot enrich");
            assertThat(source.getInfo().getTitle()).isEqualTo("Before");
        });
    }

    @Test
    void mapperLookupHasReflectionHint() throws Exception {
        var hints = new RuntimeHints();
        new SpringdocJson.Hints().registerHints(hints, getClass().getClassLoader());
        var method = ObjectMapperProvider.class.getMethod("jsonMapper");
        assertThat(RuntimeHintsPredicates.reflection().onMethodInvocation(method).test(hints)).isTrue();
    }
}
