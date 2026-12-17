# Module boundaries and compatibility

[한국어 설계 검토](architecture.ko.md)

The same Java 17 binaries run on Spring Boot 4.0, 4.1 and 4.2. The application owns the Boot BOM, web stack and Springdoc version. The starters follow the [Spring Boot guidance for third-party starters](https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html).

## Dependencies

```mermaid
flowchart TD
    SpringdocStarter["overlay-spring-boot-starter-springdoc"] --> Base["overlay-spring-boot-starter"]
    SpringdocStarter --> Adapter["overlay-springdoc"]
    Adapter -. optional .-> Springdoc["Application's Springdoc MVC or WebFlux starter"]
    Adapter -. optional .-> Config["overlay-spring-boot"]
    Base --> Engine["overlay-core"]
    Base --> Config
    Base --> Boot["spring-boot-starter"]
    CatalogStarter["overlay-spring-boot-starter-api-catalog"] --> Discovery["overlay-api-catalog"]
    CatalogStarter --> Config
    CatalogStarter --> Boot
    Config -. optional .-> Engine
    Config -. optional .-> Discovery
```

| Module | Responsibility | Change it when |
| --- | --- | --- |
| [overlay-core](../overlay-core) | Overlay parsing, validation, JSONPath, action execution and reporting | Overlay semantics change |
| [overlay-api-catalog](../overlay-api-catalog) | RFC 9727 discovery links and RFC 9264 JSON output | Catalog model or serialization changes |
| [overlay-spring-boot](../overlay-spring-boot) | Independent auto-configurations for processing and publishing, property binding, resource loading and HTTP handling | Spring lifecycle or HTTP behavior changes |
| [overlay-springdoc](../overlay-springdoc) | Model conversion, group registration, mapper compatibility | Springdoc changes its public API |
| [overlay-spring-boot-starter](../overlay-spring-boot-starter/build.gradle.kts) | Core, auto-configuration and Boot starter dependencies | Default engine dependencies change |
| [overlay-spring-boot-starter-springdoc](../overlay-spring-boot-starter-springdoc/build.gradle.kts) | Base starter and the Springdoc adapter | Springdoc integration dependencies change |
| [overlay-spring-boot-starter-api-catalog](../overlay-spring-boot-starter-api-catalog/build.gradle.kts) | Catalog, auto-configuration and Boot starter dependencies | Discovery dependencies change |

The three starter JARs contain no application code. The integration JARs register their auto-configurations in `AutoConfiguration.imports`. The build generates both Spring configuration metadata and auto-configuration metadata. Applications use the starters without adding component scans or enable annotations.

The auto-configuration modules use `compileOnly` for optional integrations. The catalog can publish links without loading Springdoc or the Overlay engine. The base Overlay starter works without a web stack. The Springdoc starter leaves the choice of MVC, WebFlux and Swagger UI to the application.

## Why one set of binaries works

Separate artifacts for each Boot minor would still have to handle two mapper signatures within the 4.1 line. In [Springdoc 3.2.0](https://github.com/springdoc/springdoc-openapi/blob/v3.2.0/springdoc-openapi-starter-common/src/main/java/org/springdoc/core/providers/ObjectMapperProvider.java), `jsonMapper()` returns `com.fasterxml.jackson.databind.ObjectMapper`. In [3.2.1](https://github.com/springdoc/springdoc-openapi/blob/v3.2.1/springdoc-openapi-starter-common/src/main/java/org/springdoc/core/providers/ObjectMapperProvider.java), it returns `tools.jackson.databind.ObjectMapper`. The JVM includes the return type in the method descriptor. A direct call compiled for one signature can fail on the other with `NoSuchMethodError`.

[SpringdocJson](../overlay-springdoc/src/main/java/io/overlay12/springdoc/SpringdocJson.java) looks up that single public method by name. It selects the conversion code using the actual mapper instance, preserving Springdoc's modules and mixins. The Jackson 2 branch lives in a separate nested class. The adapter uses `compileOnly` for Jackson 2 and registers a reflection hint for the method. Native image builds have not been tested.

The [sample build convention](../buildSrc/src/main/kotlin/overlay.sample.gradle.kts) imports the application's Boot BOM as a Gradle `enforcedPlatform`. This keeps the sample on the selected patch even when a transitive dependency requests a newer version. The [library convention](../buildSrc/src/main/kotlin/overlay.library.gradle.kts) publishes each library with its own POM and Gradle Module Metadata. Only the seven libraries apply `maven-publish`. The [JitPack build](../jitpack.yml) omits the `.module` file because JitPack rewrites the source URL to point to the binary JAR. Gradle then uses the POM and the standard `sources` classifier.

By default the samples depend on Gradle projects. For a compatibility run, `-PoverlaySource=local` or `-PoverlaySource=jitpack` selects external modules. The [repository filter](../settings.gradle.kts) restricts that group to the selected repository. [VerifyOverlayJars](../buildSrc/src/main/kotlin/VerifyOverlayJars.kt) checks all seven JARs inside the executable PetClinic archive against the resolved runtime files. The same task requests source archives through Gradle and records their checksums.

## When work happens

1. `OverlayAutoConfiguration` backs off if the engine is absent or disabled. The default pipeline loads UTF-8 sources and compiles the actions once. Missing resources and malformed overlays stop startup.
2. `OverlaySpringdocConfiguration` registers the optional group before Springdoc decides how to configure its group caches. The adapter requires a web app, Springdoc, an active document transformer and enabled API docs.
3. Springdoc selects the operations for each group. The group customizer serializes its model, applies each plan in order and reads the result into a new model. It copies the result back after all stages succeed. Match and type errors can first surface when a client requests the document.
4. `ApiCatalogAutoConfiguration` separately builds the explicit endpoint index. It needs no generated document at startup. A shared Spring Web handler serves GET and HEAD on MVC and WebFlux, with an ETag over the UTF-8 bytes.

The discovery document links to the selected Springdoc group. It does not traverse controllers, reprocess the OpenAPI document or publish every operation it finds. This keeps discovery independent of Springdoc's cache and lets publishers list partner APIs.

See [customization](customization.md) for replacement beans and [testing](testing.md) for the version matrix.
