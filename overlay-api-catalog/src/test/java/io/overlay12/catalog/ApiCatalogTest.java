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
    void rejectsMalformedLinkMediaTypes() {
        var tooLong = "a".repeat(128);
        for (String type : List.of("", "plain", "/", "/json", "application/", "application/json/xml",
                "application/js on", "application/ json", "application/+json", "*/*", "app/téxt",
                "text/a@b", "text/plain; charset", "text/html; charset=", "text/plain; x=\"open",
                "text/plain; x=y\n", tooLong + "/json", "text/" + tooLong)) {
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> new Link("service-desc", URI.create("/spec"), type, null), type);
            assertTrue(failure.getMessage().contains("Invalid link media type"));
        }
    }

    @Test
    void preservesMediaTypeSpellingAndExistingParameterizedHints() {
        var longest = "a".repeat(127);
        for (String type : List.of("Application/Vnd.Example+Json", "a/1!#$&^_.+-", longest + "/" + longest,
                "text/plain; charset=utf-8", ApiCatalog.CONTENT_TYPE,
                "text/plain; x=\"a;b\"; y=z", "text/plain; x=\"quoted \\\"word\\\"\"")) {
            var link = new Link("service-desc", URI.create("/spec"), type, null);
            var catalog = ApiCatalog.builder(ORIGIN).item("/orders", null, link).build();
            assertEquals(type, JSON.readTree(catalog.json()).at("/linkset/1/service-desc/0/type").asString());
        }
        var untyped = new Link("status", URI.create("/health"), null, null);
        var catalog = ApiCatalog.builder(ORIGIN).item("/orders", null, untyped).build();
        assertFalse(JSON.readTree(catalog.json()).at("/linkset/1/status/0").has("type"));
    }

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
    void groupsExtensionRelationsPerAnchorWithoutFoldingTargets() {
        var relation = "https://example.org/Info/café";
        var alias = "HTTPS://example.org/info/caf%c3%a9";
        var first = new Link(relation, URI.create("/A"), null, "First");
        var second = new Link(alias, URI.create("/a"), null, "Second");
        var set = JSON.readTree(ApiCatalog.builder(ORIGIN)
                .item("/one", null, first, second)
                .item("/two", null, second, first).build().json()).get("linkset");
        assertEquals(2, set.get(1).size());
        var targets = set.get(1).get("https://example.org/Info/caf%C3%A9");
        assertEquals(2, targets.size());
        assertEquals("https://clinic.example.org/A", targets.at("/0/href").asString());
        assertEquals("https://clinic.example.org/a", targets.at("/1/href").asString());
        assertEquals(2, set.get(2).size());
        assertEquals("Second", set.get(2).get(alias).at("/0/title").asString());
        assertEquals("First", set.get(2).get(alias).at("/1/title").asString());
        assertEquals(relation, first.rel());
    }

    @Test
    void distinguishesEscapedSeparatorsInExtensionRelations() {
        var catalog = ApiCatalog.builder(ORIGIN).item("/api", null,
                new Link("urn:example:a%2Fb", URI.create("/one"), null, null),
                new Link("urn:example:a/b", URI.create("/two"), null, null)).build();
        var context = JSON.readTree(catalog.json()).at("/linkset/1");
        assertTrue(context.has("urn:example:a%2Fb"));
        assertTrue(context.has("urn:example:a/b"));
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
    void rejectsDuplicatePublishedAddressesInEitherOrder() {
        var unicode = URI.create("/café");
        var encoded = ORIGIN.resolve("/caf%C3%A9");
        for (var first : List.of(unicode, encoded)) {
            var other = first.equals(unicode) ? encoded : unicode;
            var items = ApiCatalog.builder(ORIGIN).item(first, "First", List.of(Link.description("/a")));
            var catalogs = ApiCatalog.builder(ORIGIN).catalog(first);
            assertThrows(IllegalArgumentException.class,
                    () -> items.item(other, "Other", List.of(Link.description("/b"))));
            assertThrows(IllegalArgumentException.class, () -> catalogs.catalog(other));
        }
        var builder = ApiCatalog.builder(ORIGIN).item("/café", null);
        assertThrows(IllegalArgumentException.class, () -> builder.item("/caf%c3%a9", null));
    }

    @Test
    void publishesMatchingAsciiAnchorsWithoutDecodingReservedSeparators() {
        var catalog = ApiCatalog.builder(ORIGIN).item("/café", null, Link.description("/a"))
                .item("/x%2Fy", null).item("/x/y", null).build();
        var contexts = JSON.readTree(catalog.json()).get("linkset");
        var items = contexts.at("/0/item");
        assertEquals("https://clinic.example.org/caf%C3%A9", items.at("/0/href").asString());
        assertEquals(items.at("/0/href"), contexts.at("/1/anchor"));
        assertEquals("https://clinic.example.org/x%2Fy", items.at("/1/href").asString());
        assertEquals("https://clinic.example.org/x/y", items.at("/2/href").asString());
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
