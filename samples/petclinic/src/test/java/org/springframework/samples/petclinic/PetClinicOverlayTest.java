package org.springframework.samples.petclinic;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

import io.overlay12.boot.OverlayPipeline;
import org.junit.jupiter.api.Test;
import org.springdoc.core.providers.ObjectMapperProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "openapi.catalog.origin=https://clinic.example.org")
class PetClinicOverlayTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(15)).build();
    private static final String DOCS = "/v3/api-docs";
    private static final Path SNAPSHOTS = Path.of(System.getProperty("petclinic.snapshots", "build/comparison"));
    private static final String CATALOG = DOCS + "/catalog";
    private static final String OWNERS = "/paths/~1api~1owners/get";
    private static final String VISITS = "/paths/~1api~1visits/get";
    private static final String DISCOVERY = "/.well-known/api-catalog";
    private static final String PUBLIC = "https://clinic.example.org";

    @LocalServerPort int port;
    @Autowired OverlayPipeline pipeline;

    @Test
    void runtimeVersionsMatchTheRequestedVersions() throws Exception {
        var metadata = new Properties();
        try (var in = ObjectMapperProvider.class.getResourceAsStream(
                "/META-INF/maven/org.springdoc/springdoc-openapi-starter-common/pom.properties")) {
            assertThat(in).isNotNull();
            metadata.load(in);
        }
        String boot = SpringBootVersion.getVersion();
        String springdoc = metadata.getProperty("version");
        String mapper = ObjectMapperProvider.class.getMethod("jsonMapper").getReturnType().getName();
        assertThat(boot).isEqualTo(System.getProperty("expected.boot"));
        assertThat(springdoc).isEqualTo(System.getProperty("expected.springdoc"));
        System.out.printf("PETCLINIC_RUNTIME boot=%s springdoc=%s mapper=%s java=%s%n",
                boot, springdoc, mapper, Runtime.version());
    }

    @Test
    void servesLiveOwnerAndVetDataFromH2() throws Exception {
        assertThat(json("/api/owners/1").path("lastName").asString()).isEqualTo("Franklin");
        assertThat(json("/api/owners").size()).isPositive();
        assertThat(json("/api/vets").size()).isEqualTo(6);
    }

    @Test
    void appliesOnlyToCatalogAndKeepsSpringdocSchemas() throws Exception {
        JsonNode original = json(DOCS);
        JsonNode catalog = json(CATALOG);
        assertThat(original.at("/info/title").asString()).isEqualTo("REST Petclinic backend API documentation");
        assertThat(original.at("/info/license/extensions").isMissingNode()).isTrue();
        assertThat(original.at("/components/schemas/User").isObject()).isTrue();
        assertThat(original.at(OWNERS + "/x-catalog").isMissingNode()).isTrue();
        assertThat(original.at("/paths/~1api~1users/post").isObject()).isTrue();
        assertThat(original.at("/paths/~1api~1v2~1owners/get").isObject()).isTrue();
        assertThat(catalog.at("/info/title").asString()).isEqualTo("PetClinic Business Catalog");
        assertThat(catalog.at("/info/license/extensions").isMissingNode()).isTrue();
        assertThat(catalog.at("/components/schemas/User").isMissingNode()).isTrue();
        assertThat(catalog.at("/components/schemas/Role").isMissingNode()).isTrue();
        for (var tag : catalog.get("tags")) {
            assertThat(tag.path("name").asString()).isNotEqualTo("users");
        }
        assertThat(catalog.toString()).doesNotContain("#/components/schemas/User", "#/components/schemas/Role");
        assertThat(catalog.at("/paths/~1api~1users").isMissingNode()).isTrue();
        assertThat(catalog.at("/paths/~1api~1v2~1owners").isMissingNode()).isTrue();
        assertThat(catalog.at(OWNERS + "/operationId").asString()).isEqualTo("listOwners");
        assertThat(catalog.at(OWNERS + "/x-catalog/capability").asString()).isEqualTo("owner-management");
        assertThat(catalog.at(OWNERS + "/x-catalog/domain").asString()).isEqualTo("veterinary-care");
        assertThat(catalog.at(VISITS + "/x-catalog/functions/1").asString()).isEqualTo("review-visits");
        assertThat(catalog.at("/paths/~1api~1owners~1{ownerId}~1pets~1{petId}~1visits/post/x-catalog/functions").size())
                .isEqualTo(1);
        assertThat(catalog.at(OWNERS + "/responses/200").isObject()).isTrue();
        assertThat(catalog.at(OWNERS + "/responses")).isEqualTo(original.at(OWNERS + "/responses"));
        assertThat(catalog.at("/components/schemas/Owner").isObject()
                || catalog.at("/components/schemas/OwnerDto").isObject()).isTrue();
        assertThat(json(CATALOG)).isEqualTo(catalog);
        assertThat(json(DOCS)).isEqualTo(original);
        Path snapshots = Files.createDirectories(SNAPSHOTS);
        Files.writeString(snapshots.resolve("original.json"), original.toPrettyString());
        Files.writeString(snapshots.resolve("catalog.json"), catalog.toPrettyString());
        System.out.printf("PETCLINIC_PATHS original=%d catalog=%d%n",
                original.get("paths").size(), catalog.get("paths").size());
    }

    @Test
    void providesYamlAndSwaggerUiGroup() throws Exception {
        JsonNode yaml = YAMLMapper.builder().build().readTree(get(DOCS + ".yaml/catalog"));
        assertThat(yaml.at(OWNERS + "/x-catalog/domain").asString()).isEqualTo("veterinary-care");
        var urls = new java.util.HashMap<String, String>();
        for (var entry : json(DOCS + "/swagger-config").get("urls")) {
            urls.put(entry.path("name").asString(), entry.path("url").asString());
        }
        assertThat(urls).containsEntry("Original", "/v3/api-docs")
                .containsEntry("PetClinic Catalog", "/v3/api-docs/catalog");
        assertThat(get("/swagger-ui/index.html")).contains("Swagger UI");
    }

    @Test
    void discoversWorkingEndpointsAndTheirBusinessCatalog() throws Exception {
        var response = CLIENT.send(discovery().GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        checkCatalogHeaders(response);
        var body = JSON.readTree(response.body());
        assertThat(body.size()).isEqualTo(1);
        var contexts = body.get("linkset");
        assertThat(contexts.size()).isEqualTo(3);
        assertThat(contexts.at("/0/anchor").asString()).isEqualTo(PUBLIC + DISCOVERY);
        var items = contexts.at("/0/item");
        assertThat(items.size()).isEqualTo(2);
        for (int i = 0; i < items.size(); i++) {
            String path = i == 0 ? "/api/owners" : "/api/visits";
            var item = items.get(i);
            assertThat(item.get("href").asString()).isEqualTo(PUBLIC + path);
            assertThat(json(path).size()).isPositive();
            var context = contexts.get(i + 1);
            assertThat(context.get("anchor")).isEqualTo(item.get("href"));
            var descriptor = context.at("/service-desc/0/href").asString();
            assertThat(descriptor).isEqualTo(PUBLIC + CATALOG);
            var api = json(URI.create(descriptor).getPath());
            var operation = api.path("paths").path(path).path("get");
            assertThat(operation.at("/x-catalog/capability").asString())
                    .isEqualTo(i == 0 ? "owner-management" : "visit-management");
            assertThat(context.at("/service-doc/0/href").asString()).isEqualTo(PUBLIC + "/swagger-ui/index.html");
        }
        Files.writeString(Files.createDirectories(SNAPSHOTS).resolve("linkset.json"),
                body.toPrettyString());
    }

    @Test
    void headAdvertisesTheCatalogAndConditionalGetsWork() throws Exception {
        var head = CLIENT.send(discovery().method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(head.statusCode()).isEqualTo(200);
        checkCatalogHeaders(head);
        assertThat(head.body()).isEmpty();
        var etag = head.headers().firstValue("ETag").orElseThrow();
        var cached = CLIENT.send(discovery().header("If-None-Match", etag).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(cached.statusCode()).isEqualTo(304);
        assertThat(cached.body()).isEmpty();
    }

    private HttpRequest.Builder discovery() {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + DISCOVERY))
                .timeout(Duration.ofSeconds(15)).header("Accept", "application/linkset+json");
    }

    private void checkCatalogHeaders(HttpResponse<?> response) {
        assertThat(response.headers().firstValue("Content-Type").orElseThrow())
                .startsWith("application/linkset+json").contains("profile=\"https://www.rfc-editor.org/info/rfc9727\"");
        assertThat(response.headers().firstValue("Link").orElseThrow())
                .isEqualTo("<" + PUBLIC + DISCOVERY + ">; rel=\"api-catalog\"");
    }

    @Test
    void reportsMatchesForEachFileInOrder() throws Exception {
        var report = pipeline.applyWithReport(get(DOCS));
        assertThat(report.stages()).hasSize(2).allSatisfy(stage -> assertThat(stage.unmatched()).isEmpty());
        assertThat(report.stages().get(0).overlayUri().toString()).isEqualTo("classpath:/overlays/clinic.yaml");
        assertThat(report.stages().get(1).reports().get(0).matches()).isEqualTo(2);
        assertThat(report.stages().get(1).reports().get(4).matches()).isEqualTo(4);
    }

    private JsonNode json(String path) throws Exception {
        return JSON.readTree(get(path));
    }

    private String get(String path) throws IOException, InterruptedException {
        var uri = URI.create("http://127.0.0.1:" + port + path);
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).GET().build();
        var response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s", path).isEqualTo(200);
        return response.body();
    }
}
