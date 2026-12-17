# OpenAPI Overlay for Java

Add business metadata to an OpenAPI document without editing the generated file. The Java 17 library applies [OpenAPI Overlay 1.2.0](https://spec.openapis.org/overlay/v1.2.0.html) to JSON or YAML. Springdoc can serve the result alongside the original. An optional [RFC 9727](https://www.rfc-editor.org/rfc/rfc9727.html) endpoint lets clients discover the APIs and their documentation.

## Try it with PetClinic

Use JDK 17 or later. The repository includes the Gradle Wrapper. Run this command from the repository root, using `.\gradlew.bat` on Windows.

```sh
./gradlew :samples:petclinic:bootRun
```

Open [Swagger UI](http://127.0.0.1:9966/swagger-ui/index.html). Select **PetClinic Catalog** and expand **GET /api/owners**. The [overlays](samples/petclinic/src/main/resources/overlays) add this field to the operation.

```json
{
  "x-catalog": {
    "capability": "owner-management",
    "functions": ["find-owner", "schedule-visit"],
    "domain": "veterinary-care",
    "system": "petclinic",
    "owner": "clinic-team"
  }
}
```

Switch to **Original** to see the same operation without `x-catalog`. The sample uses H2, disables authentication and listens on the loopback interface.

| Local endpoint | What to check |
| --- | --- |
| [`/v3/api-docs`](http://127.0.0.1:9966/v3/api-docs) | The original 19 paths |
| [`/v3/api-docs/catalog`](http://127.0.0.1:9966/v3/api-docs/catalog) | 15 paths with business metadata on four operations |
| [`/.well-known/api-catalog`](http://127.0.0.1:9966/.well-known/api-catalog) | Links to the owners and visits APIs, their OpenAPI description and Swagger UI |

The overlays change documentation only. Hiding a path leaves its handler and access rules in place.

## Install

Choose the [JitPack](https://jitpack.io/#brody-0125/openapi-overlay-java/0.2.1) modules your application needs.

| Use case | Artifact |
| --- | --- |
| Apply overlays in Java | `overlay-core` |
| Load and apply overlays in Spring Boot | `overlay-spring-boot-starter` |
| Add overlays to an existing Springdoc application | `overlay-spring-boot-starter-springdoc` |
| Build an RFC 9727 catalog in Java | `overlay-api-catalog` |
| Serve a catalog in Spring MVC or WebFlux | `overlay-spring-boot-starter-api-catalog` |

The Springdoc starter includes the base Overlay starter. Keep the Springdoc MVC or WebFlux dependency you already use. Add the API catalog starter separately if you want discovery.

### Gradle Kotlin DSL

```kotlin
repositories {
    mavenCentral()
    maven("https://jitpack.io") {
        content { includeGroup("com.github.brody-0125.openapi-overlay-java") }
    }
}

dependencies {
    implementation("com.github.brody-0125.openapi-overlay-java:overlay-spring-boot-starter-springdoc:0.2.1")
}
```

### Gradle Groovy DSL

```groovy
repositories {
    mavenCentral()
    maven {
        url = uri('https://jitpack.io')
        content { includeGroup('com.github.brody-0125.openapi-overlay-java') }
    }
}

dependencies {
    implementation 'com.github.brody-0125.openapi-overlay-java:overlay-spring-boot-starter-springdoc:0.2.1'
}
```

### Spring versions

Use your application's Spring Boot BOM and pick a compatible [Springdoc starter](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot).

| Spring Boot | Springdoc | Tested example |
| --- | --- | --- |
| 4.0.x | 3.0.x | 4.0.10 + 3.0.3 |
| 4.1.x | 3.1.x or 3.2.x | 4.1.3 + 3.2.1 |
| 4.2.x | 3.2.1 or 3.3.x | 4.2.0 + 3.3.0 |

If you use Gradle's native dependency management, pin the application's Boot version with `enforcedPlatform`. For example, a Boot 4.1 application can use `implementation(enforcedPlatform("org.springframework.boot:spring-boot-dependencies:4.1.3"))`. The [sample projects](samples) follow this approach. Applications using Spring's dependency management plugin can keep their existing Boot BOM.

## Publish a Springdoc group

This example assumes an operation with `operationId: listOrders`. Save the overlay as `src/main/resources/catalog.yaml`. Replace `listOrders` with an operation ID from your own `/v3/api-docs`.

```yaml
overlay: 1.2.0
info:
  title: Order catalog
  version: '1'
actions:
  - target: "$.paths.*[?@.operationId == 'listOrders']"
    update:
      x-catalog:
        domain: commerce
```

Add these settings to `application.yaml`.

```yaml
openapi:
  overlay:
    locations:
      - classpath:catalog.yaml
    fail-on-unmatched-target: true
    springdoc:
      enabled: true
      group: catalog
springdoc:
  swagger-ui:
    show-extensions: true
```

Request `/v3/api-docs/catalog`. The `listOrders` operation now has `x-catalog.domain` set to `commerce`. The default document at `/v3/api-docs` stays unchanged.

Strict matching makes a stale operation ID fail when Springdoc generates the document. By default, an action that matches nothing succeeds. See [configuration and custom groups](docs/customization.md) for loading rules and extension points.

## Discover APIs

With `overlay-spring-boot-starter-api-catalog` and a web stack, add `catalog` alongside `overlay` under the existing `openapi` key. Replace the origin and paths with your public addresses.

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
```

`GET /.well-known/api-catalog` returns a JSON Linkset. `HEAD` advertises the catalog in the `Link` header. Only the endpoints you list appear in the index. See [API discovery](docs/api-catalog.md) for HTTPS deployment, nested catalogs and Java usage.

## Apply an overlay in Java

Use `overlay-core` with the [example OpenAPI document](examples/openapi.yaml) and [reusable action](examples/catalog.yaml).

```java
import io.overlay12.OverlayProcessor;
import java.nio.file.Files;
import java.nio.file.Path;

class Catalog {
    public static void main(String[] args) throws Exception {
        var source = Path.of("examples/openapi.yaml");
        var overlay = Path.of("examples/catalog.yaml");
        var plan = new OverlayProcessor().compile(Files.readString(overlay), overlay.toUri());
        var result = plan.apply(source.toUri(), Files.readString(source));
        System.out.println(result.yaml());
        System.out.println(result.reports());
    }
}
```

Reuse the compiled overlay across documents. Each call returns its own JSON, YAML and action reports. [Overlay behavior](docs/overlay.md) covers `extends`, `$self`, JSONPath, merge rules and validation limits.

## Development

```sh
./gradlew clean build
./gradlew :samples:petclinic:bootJar
java -jar samples/petclinic/build/libs/petclinic-overlay.jar
```

The first command builds all seven libraries and tests them with four sample applications. The sample tests use local servers and require the JDK's `keytool`. To build only the libraries, run `./gradlew -PlibrariesOnly clean build`.

See [testing](docs/testing.md) for release verification and the compatibility matrix. The [architecture guide](docs/architecture.md) explains the module boundaries and mapper compatibility.

[Apache License 2.0](LICENSE) · [Third-party notices](THIRD-PARTY.md)
