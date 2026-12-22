package io.overlay12.catalog;

import java.net.URI;
import java.util.List;

import io.overlay12.catalog.ApiCatalog.Link;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class ApiCatalogTest {
    private static final URI ORIGIN = URI.create("https://clinic.example.org");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void publishesAnItemEvenWithoutAuxiliaryLinks() {
        var catalog = ApiCatalog.builder(ORIGIN).item("/api/owners", "보호자 조회").build();
        assertEquals(URI.create("https://clinic.example.org/.well-known/api-catalog"), catalog.uri());
        assertEquals("<https://clinic.example.org/.well-known/api-catalog>; rel=\"api-catalog\"", catalog.linkHeader());
        assertEquals(JSON.readTree("""
                {"linkset": [{
                  "anchor": "https://clinic.example.org/.well-known/api-catalog",
                  "item": [{"href": "https://clinic.example.org/api/owners", "title": "보호자 조회"}]
                }]}
                """), JSON.readTree(catalog.json()));
    }

    @Test
    void groupsMultipleTargetsAndChildCatalogsByRelation() {
        var catalog = ApiCatalog.builder(ORIGIN)
                .item("/api/visits", null, Link.description("/v3/api-docs/catalog"),
                        new Link("service-desc", URI.create("/v3/api-docs.yaml/catalog"), "application/yaml", "YAML"),
                        Link.documentation("https://docs.example.org/#visits"),
                        new Link("https://clinic.example.org/relations/pricing", URI.create("/terms"), null, null))
                .item("https://vet.example.org/api", "Veterinarians")
                .catalog(URI.create("https://partners.example.org/.well-known/api-catalog")).build();
        var root = JSON.readTree(catalog.json());
        assertEquals(1, root.size());
        var set = root.get("linkset");
        assertEquals(2, set.size());
        assertEquals(2, set.at("/0/item").size());
        assertFalse(set.at("/0/item/0").has("title"));
        assertEquals("https://partners.example.org/.well-known/api-catalog", set.at("/0/api-catalog/0/href").asString());
        assertEquals(set.at("/0/item/0/href"), set.at("/1/anchor"));
        assertEquals("application/json", set.at("/1/service-desc/0/type").asString());
        assertEquals("YAML", set.at("/1/service-desc/1/title").asString());
        assertEquals("https://docs.example.org/#visits", set.at("/1/service-doc/0/href").asString());
        assertEquals("https://clinic.example.org/terms",
                set.get(1).get("https://clinic.example.org/relations/pricing").at("/0/href").asString());
    }

    @Test
    void publishesAnIndexWithOnlyChildCatalogs() {
        var catalog = ApiCatalog.builder(ORIGIN)
                .catalog(URI.create("/business/.well-known/api-catalog"))
                .catalog(URI.create("https://partners.example.org/.well-known/api-catalog")).build();
        assertEquals(JSON.readTree("""
                {"linkset":[{
                  "anchor":"https://clinic.example.org/.well-known/api-catalog",
                  "api-catalog":[
                    {"href":"https://clinic.example.org/business/.well-known/api-catalog","type":"application/linkset+json"},
                    {"href":"https://partners.example.org/.well-known/api-catalog","type":"application/linkset+json"}
                  ]
                }]}
                """), JSON.readTree(catalog.json()));
    }

    @Test
    void keepsPreviouslyBuiltDocumentsUnchanged() {
        var builder = ApiCatalog.builder(ORIGIN).item("/v1", "One");
        var first = builder.build();
        var second = builder.item("/v2", "Two").build();
        assertEquals(1, JSON.readTree(first.json()).at("/linkset/0/item").size());
        assertEquals(2, JSON.readTree(second.json()).at("/linkset/0/item").size());
    }

    @Test
    void rejectsMissingEndpointsOrAmbiguousAnchors() {
        assertThrows(IllegalArgumentException.class, () -> ApiCatalog.builder(ORIGIN).build());
        var builder = ApiCatalog.builder(ORIGIN).item("/api", null);
        assertThrows(IllegalArgumentException.class, () -> builder.item("https://clinic.example.org/api", null));
        assertThrows(IllegalArgumentException.class, () -> builder.item(ApiCatalog.PATH, null));
        assertThrows(IllegalArgumentException.class, () -> builder.catalog(URI.create(ApiCatalog.PATH)));
        builder.catalog(URI.create("/partners"));
        assertThrows(IllegalArgumentException.class, () -> builder.catalog(ORIGIN.resolve("/partners")));
        assertThrows(IllegalArgumentException.class, () -> builder.item("api", null));
        assertThrows(IllegalArgumentException.class, () -> builder.item("//other.example.org", null));
    }

    @Test
    void requiresExplicitPublicOriginsAndValidRelations() {
        for (String invalid : List.of("https://user@example.org", "https://example.org/path",
                "/local", "https://example.org?query", "https://example.org#fragment", "file:/tmp")) {
            assertThrows(IllegalArgumentException.class, () -> ApiCatalog.builder(URI.create(invalid)), invalid);
        }
        for (String invalid : List.of("anchor", "two words", "Invalid", "")) {
            assertThrows(IllegalArgumentException.class, () -> new Link(invalid, ORIGIN, null, null), invalid);
        }
        assertThrows(IllegalArgumentException.class, () -> new Link("service-doc", ORIGIN, "text", null));
    }
}
