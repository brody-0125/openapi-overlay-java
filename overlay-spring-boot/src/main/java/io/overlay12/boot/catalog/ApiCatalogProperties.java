package io.overlay12.boot.catalog;

import java.net.URI;
import java.util.List;

import io.overlay12.catalog.ApiCatalog;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param enabled Whether to publish an RFC 9727 catalog.
 * @param origin Public HTTP(S) origin of the publisher, for example https://api.example.org.
 * @param items Direct API endpoints to advertise; may be empty when catalogs are configured.
 * @param catalogs Optional list of other API catalogs to link to.
 */
@ConfigurationProperties("openapi.catalog")
public record ApiCatalogProperties(
        @DefaultValue("false") boolean enabled, URI origin, List<Item> items, List<URI> catalogs) {

    public ApiCatalogProperties {
        items = items == null ? List.of() : List.copyOf(items);
        catalogs = catalogs == null ? List.of() : List.copyOf(catalogs);
    }

    /** An endpoint and the links to its documentation, policy, status or other resources. */
    public record Item(URI href, String title, List<ApiCatalog.Link> links) {
        public Item {
            links = links == null ? List.of() : List.copyOf(links);
        }
    }

    ApiCatalog build() {
        if (origin == null) {
            throw new IllegalArgumentException("Set openapi.catalog.origin to the public HTTP(S) origin");
        }
        if (items.isEmpty() && catalogs.isEmpty()) {
            throw new IllegalArgumentException("Configure at least one openapi.catalog.items or openapi.catalog.catalogs entry");
        }
        var builder = ApiCatalog.builder(origin);
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            if (item.href() == null) {
                throw new IllegalArgumentException("Missing openapi.catalog.items[" + i + "].href");
            }
            builder.item(item.href(), item.title(), item.links());
        }
        catalogs.forEach(builder::catalog);
        return builder.build();
    }
}
