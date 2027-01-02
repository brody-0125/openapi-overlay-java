package io.overlay12.boot.catalog;

import java.net.URI;

import io.overlay12.catalog.ApiCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ApiCatalogAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ApiCatalogAutoConfiguration.class));

    @Test
    void publisherIsOptIn() {
        runner.run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean(ApiCatalog.class));
        runner.withPropertyValues("openapi.catalog.enabled=false")
                .run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean(ApiCatalog.class));
    }

    @Test
    void skipsConfigurationWithoutTheOptionalCatalogLibrary() {
        runner.withPropertyValues("openapi.catalog.enabled=true")
                .withClassLoader(new FilteredClassLoader(ApiCatalog.class))
                .run(ctx -> assertThat(ctx).hasNotFailed().doesNotHaveBean("apiCatalog"));
    }

    @Test
    void supportsOfflineGenerationWithoutTheOverlayEngineOrWeb() {
        runner.withClassLoader(new FilteredClassLoader("org.springframework.web", "io.overlay12.OverlayProcessor"))
                .withPropertyValues("openapi.catalog.enabled=true", "openapi.catalog.origin=https://api.example.org",
                        "openapi.catalog.items[0].href=/accounts", "openapi.catalog.items[0].title=Accounts",
                        "openapi.catalog.items[0].links[0].rel=status", "openapi.catalog.items[0].links[0].href=/health",
                        "openapi.catalog.catalogs[0]=https://partners.example.org/.well-known/api-catalog")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed().hasSingleBean(ApiCatalog.class).doesNotHaveBean("apiCatalogEndpoint");
                    assertThat(ctx.getBean(ApiCatalog.class).json()).contains("https://api.example.org/accounts",
                            "Accounts", "https://api.example.org/health", "https://partners.example.org/.well-known/api-catalog");
                });
    }

    @Test
    void publishesAnIndexWithOnlyConfiguredChildCatalogs() {
        runner.withPropertyValues("openapi.catalog.enabled=true", "openapi.catalog.origin=https://api.example.org",
                        "openapi.catalog.catalogs[0]=/business/.well-known/api-catalog",
                        "openapi.catalog.catalogs[1]=https://partners.example.org/.well-known/api-catalog")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed().hasSingleBean(ApiCatalog.class);
                    assertThat(ctx.getBean(ApiCatalog.class).json())
                            .contains("\"api-catalog\"", "https://api.example.org/business/.well-known/api-catalog",
                                    "https://partners.example.org/.well-known/api-catalog")
                            .doesNotContain("\"item\"");
                });
    }

    @Test
    void groupsConfiguredExtensionRelationsByUriIgnoringCase() {
        runner.withPropertyValues("openapi.catalog.enabled=true", "openapi.catalog.origin=https://api.example.org",
                "openapi.catalog.items[0].href=/orders",
                "openapi.catalog.items[0].links[0].rel=urn:example:Info",
                "openapi.catalog.items[0].links[0].href=/A",
                "openapi.catalog.items[0].links[1].rel=urn:example:info",
                "openapi.catalog.items[0].links[1].href=/a").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(ApiCatalog.class).json())
                    .containsSubsequence("urn:example:Info", "https://api.example.org/A", "https://api.example.org/a")
                    .doesNotContain("urn:example:info");
        });
    }

    @Test
    void validatesLinkMediaTypesWhenBindingCatalogProperties() {
        var publisher = runner.withPropertyValues("openapi.catalog.enabled=true",
                "openapi.catalog.origin=https://api.example.org", "openapi.catalog.items[0].href=/orders",
                "openapi.catalog.items[0].links[0].rel=service-desc",
                "openapi.catalog.items[0].links[0].href=/spec");
        String type = "openapi.catalog.items[0].links[0].type=";
        publisher.withPropertyValues(type + "application/").run(ctx ->
                assertThat(ctx.getStartupFailure()).hasStackTraceContaining("Invalid link media type"));
        publisher.withPropertyValues(type + "Application/Vnd.Example+Json").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(ApiCatalog.class).json()).contains("Application/Vnd.Example+Json");
        });
    }

    @Test
    void rejectsDuplicatePublishedAddressesAtStartup() {
        var enabled = runner.withPropertyValues("openapi.catalog.enabled=true",
                "openapi.catalog.origin=https://api.example.org");
        enabled.withPropertyValues("openapi.catalog.items[0].href=/café",
                        "openapi.catalog.items[1].href=/caf%C3%A9")
                .run(ctx -> assertThat(ctx.getStartupFailure())
                        .hasStackTraceContaining("Duplicate or self-referencing API endpoint"));
        enabled.withPropertyValues("openapi.catalog.catalogs[0]=/caf%C3%A9",
                        "openapi.catalog.catalogs[1]=/café")
                .run(ctx -> assertThat(ctx.getStartupFailure())
                        .hasStackTraceContaining("Duplicate or self-referencing catalog"));
    }

    @Test
    void publisherCanSupplyItsOwnCatalogWithoutSettingProperties() {
        var catalog = ApiCatalog.builder(URI.create("https://api.example.org")).item("/users", "Users").build();
        runner.withPropertyValues("openapi.catalog.enabled=true").withBean(ApiCatalog.class, () -> catalog)
                .run(ctx -> assertThat(ctx.getBean(ApiCatalog.class)).isSameAs(catalog));
    }

    @Test
    void incompleteConfigurationFailsAtStartup() {
        var enabled = runner.withPropertyValues("openapi.catalog.enabled=true");
        enabled.run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("openapi.catalog.origin"));
        enabled.withPropertyValues("openapi.catalog.origin=https://api.example.org")
                .run(ctx -> assertThat(ctx.getStartupFailure()).hasStackTraceContaining("openapi.catalog.items"));
    }
}
