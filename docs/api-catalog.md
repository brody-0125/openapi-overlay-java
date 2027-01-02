# API discovery with RFC 9727

An API consumer can start with a server origin. For PetClinic, the client follows these links.

1. Fetch `/.well-known/api-catalog` and find `/api/owners` in `item`.
2. Find the link context whose `anchor` equals that item's `href`.
3. Fetch its `service-desc` URL, `/v3/api-docs/catalog`.
4. Read `paths["/api/owners"].get["x-catalog"]` for the business capability and available functions.

[RFC 9727](https://www.rfc-editor.org/rfc/rfc9727.html#section-4) defines the discovery URI and catalog profile. [RFC 9264](https://www.rfc-editor.org/rfc/rfc9264.html#section-4.2) defines the JSON Linkset format. PetClinic defines the `x-catalog` fields. You can change those fields without changing how clients discover the API.

## Check the HTTP response

Start [PetClinic](../README.md#try-it-with-petclinic) and run the following commands. Use `curl.exe` on Windows.

```sh
curl -I http://127.0.0.1:9966/.well-known/api-catalog
curl -H 'Accept: application/linkset+json' http://127.0.0.1:9966/.well-known/api-catalog
```

The HEAD response has no body. Both responses include these headers, along with an ETag.

```http
Content-Type: application/linkset+json; profile="https://www.rfc-editor.org/info/rfc9727"
Link: <http://127.0.0.1:9966/.well-known/api-catalog>; rel="api-catalog"
```

The server returns the GET body as UTF-8. A client can send `If-None-Match` with the current ETag to avoid downloading an unchanged document. Here is a catalog with one API.

```json
{
  "linkset": [
    {
      "anchor": "https://shop.example.org/.well-known/api-catalog",
      "item": [
        {"href": "https://shop.example.org/orders", "title": "List orders"}
      ]
    },
    {
      "anchor": "https://shop.example.org/orders",
      "service-desc": [
        {"href": "https://shop.example.org/v3/api-docs/catalog", "type": "application/json"}
      ]
    }
  ]
}
```

## Configure the publisher

Add `overlay-spring-boot-starter-api-catalog` to an application with Spring MVC or WebFlux. It can run without Springdoc or the Overlay engine. By default it registers no endpoint.

```yaml
openapi:
  catalog:
    enabled: true
    origin: https://shop.example.org
    items:
      - href: /orders
        title: List orders
        links:
          - rel: service-desc
            href: /v3/api-docs/catalog
            type: application/json
          - rel: service-doc
            href: https://docs.example.org/orders
            type: text/html
          - rel: status
            href: /status
            type: application/json
    catalogs:
      - https://partners.example.org/.well-known/api-catalog
```

| Property under `openapi.catalog` | Meaning |
| --- | --- |
| `enabled` | Defaults to `false`. Enables the catalog bean and, in a web application, the HTTP handler. |
| `origin` | Public scheme, host and optional port. The default publisher requires this value. |
| `items` | Direct API endpoints. Each item requires `href`. A title and links are optional. May be omitted when `catalogs` is configured. |
| `items[].links` | Each link has a `rel` and `href`. Use `type` for the target media type and `title` for a display label. Multiple links can share a relation. |
| `catalogs` | Other catalogs to include in the `api-catalog` relation array. |

For a link's `type` hint, use `type/subtype` (for example, `application/vnd.example+json`) or omit the hint. Each name must start with an ASCII letter or digit and contain at most 127 characters. See [RFC 6838 §4.2](https://www.rfc-editor.org/rfc/rfc6838.html#section-4.2) for the allowed punctuation. The Java builder and Spring Boot configuration reject malformed hints before publishing the catalog.

[Link hints](https://www.rfc-editor.org/rfc/rfc8288.html#section-3.4.1) differ from HTTP `Content-Type` headers. For compatibility, the publisher preserves existing hints with `; name=value` parameters, including quoted values. Use a bare media type for new hints. The catalog response still includes its own `profile` parameter.

Use a root-relative path or a full HTTP(S) URI for each link. A root-relative path resolves against `origin`. The library never copies the incoming Host header into the document. It groups links by anchor and emits an array for every relation, even when there is only one target. Use a registered relation name such as `service-meta` or an absolute URI for a custom relation. See [RFC 8631](https://www.rfc-editor.org/rfc/rfc8631.html) for service links.

Within each anchor, the publisher compares [custom relation URIs](https://www.rfc-editor.org/rfc/rfc8288.html#section-2.1.2) without regard to case. For example, if you supply `urn:example:Info` and then `urn:example:info`, look up both targets in the `urn:example:Info` array. The key uses the first URI's ASCII spelling, so `café` in a relation becomes `caf%C3%A9`. Target paths such as `/A` and `/a` keep their case and appear in the order you supplied them.

The default builder requires at least one direct API endpoint or child catalog. It rejects duplicate endpoints, duplicate child catalogs and direct links back to the catalog itself. It does not fetch or validate the existence of a target. Test the published links when you deploy the application.

To publish an index containing only subordinate catalogs, omit `items`:

```yaml
openapi:
  catalog:
    enabled: true
    origin: https://api.example.org
    catalogs:
      - /accounts/.well-known/api-catalog
      - https://partners.example.org/.well-known/api-catalog
```

The root Linkset has its own anchor and an `api-catalog` relation array, with
no `item` relation. See [RFC 9727 Appendix A.4](https://www.rfc-editor.org/rfc/rfc9727.html#appendix-A.4).

## Generate a catalog in Java

Add `overlay-api-catalog`. This example builds a complete document without a Spring application.

```java
import io.overlay12.catalog.ApiCatalog;
import java.net.URI;

class Discovery {
    public static void main(String[] args) {
        var catalog = ApiCatalog.builder(URI.create("https://shop.example.org"))
                .item("/orders", "List orders",
                        ApiCatalog.Link.description("/v3/api-docs/catalog"),
                        ApiCatalog.Link.documentation("/swagger-ui/index.html"))
                .catalog(URI.create("https://partners.example.org/.well-known/api-catalog"))
                .build();
        System.out.println(catalog.json());
        System.out.println(catalog.linkHeader());
    }
}
```

In Spring, supply an `ApiCatalog` bean to replace the property-based builder. Keep `openapi.catalog.enabled=true` to use the provided HTTP handler. A bean named `apiCatalogEndpoint` replaces the handler. The default handler precomputes the representation and ETag at startup.

## Deployment

- Serve GET and HEAD over HTTPS at the **origin root**. If your application runs under `/clinic`, route the public `/.well-known/api-catalog` to the application's `/clinic/.well-known/api-catalog` at your reverse proxy. Include `/clinic` in public item paths wherever clients need it.
- Use the public HTTPS origin in configuration even if a proxy terminates TLS. The PetClinic example uses plain HTTP on loopback for local development. Set `PETCLINIC_ORIGIN` if you change its advertised address.
- Choose which endpoints to list. The publisher never enumerates controllers. Your application controls authorization for the index, the documentation and the APIs themselves.
- For partner catalogs, list the other catalog URIs in `catalogs`. The publisher writes links without following them.
- This module implements the publisher side and the required JSON representation. It does not crawl other servers or provide a general Linkset reader.

The [standalone HTTPS test](../samples/catalog/src/test/java/example/catalog/CatalogHttpsTest.java) starts a TLS server using a temporary certificate. The [MVC](../samples/petclinic/src/test/java/org/springframework/samples/petclinic/PetClinicOverlayTest.java) and [WebFlux](../samples/webflux/src/test/java/example/reactive/WebFluxOverlayTest.java) examples exercise the same endpoint.
