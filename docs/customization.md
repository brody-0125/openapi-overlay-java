# Spring configuration and extension points

The Overlay pipeline and the [API catalog publisher](api-catalog.md) have independent switches. You can use either one by itself.

## Application properties

| Key under `openapi.overlay` | Default | Behavior |
| --- | --- | --- |
| `enabled` | `true` | Controls the Overlay beans and Springdoc adapter. |
| `locations` | Empty list | UTF-8 resource locations in application order. |
| `document-uri` | `memory:/openapi.yaml` | Absolute, fragment-free URI used to match `extends`. |
| `fail-on-unmatched-target` | `false` | Throws with the file, action index and selector if a target matches nothing. |
| `springdoc.enabled` | `false` | Registers an additional Springdoc group. |
| `springdoc.group` | `catalog` | Group identifier in the document URL. Use a unique URL segment. |
| `springdoc.display-name` | Unset | Optional label in Swagger UI. |
| `springdoc.paths-to-match` | `/**` | Springdoc include patterns without the servlet context path. |
| `springdoc.paths-to-exclude` | Empty list | Paths excluded before the overlay runs. |

Spring loads and compiles the resources once during startup. New contents take effect on restart. An empty pipeline returns its original input. Enabling automatic group publication with an empty default pipeline fails at startup.

Choose explicit `classpath:` or `file:` locations. The [PetClinic configuration](../samples/petclinic/src/main/resources/application.yaml) loads `clinic.yaml` first. The next overlay, `catalog.yaml`, copies the new `info.x-catalog` properties to selected operations. The classpath file `classpath:overlays/catalog.yaml` keeps its logical URI `classpath:/overlays/catalog.yaml` inside an executable JAR.

## Inspect the result in a Boot application

Inject `io.overlay12.boot.OverlayPipeline` when you need action reports. Inject `OverlayDocumentTransformer` when you only need the transformed text and want to allow a replacement implementation.

```java
var result = pipeline.applyWithReport(openApiText);
for (var stage : result.stages()) {
    System.out.println(stage.overlayUri());
    stage.unmatched().forEach(System.out::println);
}
String document = result.document();
```

## Use an existing Springdoc group

Keep `openapi.overlay.springdoc.enabled=false` and set `openapi.overlay.locations`. In a configuration class, attach a customizer to the group that should receive the overlay.

```java
import io.overlay12.springdoc.SpringdocOverlay;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PartnerDocs {
    @Bean
    GroupedOpenApi partner(SpringdocOverlay overlay) {
        return GroupedOpenApi.builder()
                .group("partner")
                .pathsToMatch("/orders/**")
                .addOpenApiCustomizer(overlay.customizer())
                .build();
    }
}
```

This publishes `/v3/api-docs/partner`. Register the returned customizer directly on the builder. Exposing it as a global bean can affect other documents. The [group isolation test](../overlay-springdoc/src/test/java/io/overlay12/springdoc/CustomGroupTest.java) compares the partner, staff and default documents.

If the automatic group is enabled, a bean named `overlayApiGroup` replaces it. A bean with another name adds a group. Avoid reusing an existing group identifier. Disabling `springdoc.api-docs.enabled` disables the adapter.

Springdoc generates each group separately. Global `springdoc.paths-to-match` and `springdoc.paths-to-exclude` lists can take precedence over their group equivalents. In PetClinic, `springdoc.packages-to-scan` limits the source controllers and the group excludes `/api/v2/**`. A global exclusion list would override that group exclusion. Check the actual group response in an integration test.

## Change the resource store

Define an `OverlaySourceLoader` bean to replace only the loading step. This example reads one document from an application property and delegates all other locations to Spring.

```java
import io.overlay12.boot.OverlaySourceLoader;
import io.overlay12.boot.SpringResourceOverlayLoader;
import java.net.URI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;

@Configuration(proxyBeanMethods = false)
class OverlaySources {
    @Bean
    OverlaySourceLoader sources(ResourceLoader resources, Environment environment) {
        var fallback = new SpringResourceOverlayLoader(resources);
        return location -> {
            if (location.equals("store:/orders.yaml")) {
                return new OverlaySourceLoader.Source(URI.create(location),
                        environment.getRequiredProperty("orders.overlay-text"));
            }
            return fallback.load(location);
        };
    }
}
```

Add `store:/orders.yaml` to `openapi.overlay.locations`. Return a stable absolute URI without a fragment so relative references resolve consistently. Validation, action ordering, reporting and strict matching stay in the default pipeline.

## Replace the transformation

An `OverlayDocumentTransformer` bean suppresses the default pipeline. A custom implementation used with Springdoc must be thread-safe and return an OpenAPI JSON document. Its default `isConfigured()` returns `true`. Override it if the application needs a readiness check. When supplying your own transformer, you also own its reporting and error policy.

For direct model access, `SpringdocOverlay.transform(input)` returns a new model. The group customizer copies it into the group only after the full transformation succeeds. Springdoc's model can discard unsupported fields. Use the core or the pipeline for transformations that require the serialized output.

See [customization tests](../overlay-spring-boot/src/test/java/io/overlay12/boot/CustomizationTest.java) and [Springdoc conditions](../overlay-springdoc/src/test/java/io/overlay12/springdoc/SpringdocConfigurationTest.java) for the bean replacement rules.

## Upgrading from 0.2.0 or 0.2.1

Change the dependency version to `0.2.2`. The published group, module names and Java API stay the same. If you build from source, use `./gradlew clean build` and look for JARs under each module's `build/libs` directory. See [verification](testing.md) for the sample and publication tasks.

## Upgrading from 0.1.0

- The published group is `com.github.brody-0125.openapi-overlay-java`. Java packages still begin with `io.overlay12`.
- Applications that used `overlay-springdoc` as an entry point should now use `overlay-spring-boot-starter-springdoc` and keep their Springdoc web starter.
- This release targets Boot 4 and Springdoc 3. Boot 3.5 and Springdoc 2 were used for the previous prototype and are outside this release's test matrix.
