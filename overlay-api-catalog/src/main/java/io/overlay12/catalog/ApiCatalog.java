package io.overlay12.catalog;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * An immutable RFC 9727 catalog. All public addresses come from the publisher.
 * Construction and serialization perform no network requests.
 */
public final class ApiCatalog {
    public static final String PATH = "/.well-known/api-catalog";
    public static final String MEDIA_TYPE = "application/linkset+json";
    public static final String PROFILE = "https://www.rfc-editor.org/info/rfc9727";
    public static final String CONTENT_TYPE = MEDIA_TYPE + "; profile=\"" + PROFILE + "\"";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final URI uri;
    private final String json;

    private ApiCatalog(URI uri, ObjectNode linkset) {
        this.uri = uri;
        this.json = JSON.writeValueAsString(linkset);
    }

    public URI uri() {
        return uri;
    }

    /** The complete value of the HTTP Link field for a HEAD or GET response. */
    public String linkHeader() {
        return "<" + uri.toASCIIString() + ">; rel=\"api-catalog\"";
    }

    /** RFC 9264 JSON. Encode the returned text as UTF-8 when serving it. */
    public String json() {
        return json;
    }

    /** Use the externally visible HTTP(S) origin without a path, for example https://api.example.org. */
    public static Builder builder(URI origin) {
        return new Builder(origin);
    }

    /** A link from an API endpoint, such as service-desc, service-doc, status or a URI relation. */
    public record Link(String rel, URI href, String type, String title) {
        public Link {
            if (rel == null || rel.equals("anchor")
                    || !(rel.matches("[a-z][a-z0-9.-]*") || URI.create(rel).isAbsolute())) {
                throw new IllegalArgumentException("Expected a registered relation name or an absolute relation URI");
            }
            requireAddress(href);
            if (type != null && (type.isBlank() || !type.contains("/"))) {
                throw new IllegalArgumentException("Invalid link media type: " + type);
            }
        }

        public static Link description(String location) {
            return new Link("service-desc", URI.create(location), "application/json", null);
        }

        public static Link documentation(String location) {
            return new Link("service-doc", URI.create(location), "text/html", null);
        }
    }

    public static final class Builder {
        private final URI uri;
        private final Map<URI, Item> items = new LinkedHashMap<>();
        private final Set<URI> catalogs = new LinkedHashSet<>();

        private record Item(String title, List<Link> links) {}

        private Builder(URI origin) {
            if (!absoluteHttp(origin) || origin.getRawQuery() != null || origin.getRawFragment() != null
                    || !(origin.getRawPath().isEmpty() || origin.getRawPath().equals("/"))) {
                throw new IllegalArgumentException("Expected an HTTP(S) origin without credentials, path, query or fragment");
            }
            uri = origin.resolve(PATH);
        }

        public Builder item(String href, String title, Link... links) {
            return item(URI.create(href), title, List.of(links));
        }

        /** Register an API endpoint. Links are grouped by relation under this endpoint's anchor. */
        public Builder item(URI href, String title, List<Link> links) {
            URI endpoint = resolve(href);
            if (endpoint.equals(uri) || items.putIfAbsent(endpoint, new Item(title, List.copyOf(links))) != null) {
                throw new IllegalArgumentException("Duplicate or self-referencing API endpoint: " + endpoint);
            }
            return this;
        }

        /** Link to a child or partner catalog using the api-catalog relation. */
        public Builder catalog(URI href) {
            URI target = resolve(href);
            if (target.equals(uri) || !catalogs.add(target)) {
                throw new IllegalArgumentException("Duplicate or self-referencing catalog: " + target);
            }
            return this;
        }

        public ApiCatalog build() {
            if (items.isEmpty() && catalogs.isEmpty()) {
                throw new IllegalArgumentException("The catalog must link to at least one API endpoint or child catalog");
            }
            var root = JSON.createObjectNode();
            var contexts = root.putArray("linkset");
            var index = contexts.addObject().put("anchor", uri.toASCIIString());
            items.forEach((endpoint, item) -> {
                target(index, "item", endpoint, null, item.title());
                if (!item.links().isEmpty()) {
                    var context = contexts.addObject().put("anchor", endpoint.toASCIIString());
                    for (Link link : item.links()) {
                        target(context, link.rel(), resolve(link.href()), link.type(), link.title());
                    }
                }
            });
            catalogs.forEach(address -> target(index, "api-catalog", address, MEDIA_TYPE, null));
            return new ApiCatalog(uri, root);
        }

        private URI resolve(URI href) {
            requireAddress(href);
            // Compare the addresses we publish, retaining URI equality for escape and host case.
            return URI.create(uri.resolve(href).toASCIIString());
        }

        private static void target(ObjectNode context, String relation, URI href, String type, String title) {
            // A URI relation can begin with a scheme and may contain slashes. Use a literal member name.
            ArrayNode targets = context.has(relation) ? (ArrayNode) context.get(relation) : context.putArray(relation);
            var link = targets.addObject().put("href", href.toASCIIString());
            if (type != null) link.put("type", type);
            if (title != null) link.put("title", title);
        }
    }

    private static void requireAddress(URI address) {
        Objects.requireNonNull(address, "href");
        String value = address.toString();
        if (!absoluteHttp(address) && !(value.startsWith("/") && !value.startsWith("//"))) {
            throw new IllegalArgumentException("Use an absolute HTTP(S) URI or a root-relative path: " + address);
        }
    }

    private static boolean absoluteHttp(URI uri) {
        return uri != null && uri.getHost() != null && uri.getRawUserInfo() == null
                && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
    }
}
