package example.reactive;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = WebFluxOverlayTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "springdoc.api-docs.path=/docs",
        "springdoc.api-docs.version=OPENAPI_3_0",
        "openapi.catalog.enabled=true",
        "openapi.catalog.origin=https://care.example.org",
        "openapi.catalog.items[0].href=/visits",
        "openapi.catalog.items[0].links[0].rel=service-desc",
        "openapi.catalog.items[0].links[0].href=/docs/visits",
        "openapi.overlay.locations=classpath:reactive.yaml",
        "openapi.overlay.fail-on-unmatched-target=true",
        "openapi.overlay.springdoc.enabled=true",
        "openapi.overlay.springdoc.group=visits"
})
class WebFluxOverlayTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(Visits.class)
    static class App {}

    @RestController
    static class Visits {
        @GetMapping("/visits")
        @io.swagger.v3.oas.annotations.Operation(operationId = "listVisits")
        public Mono<Map<String, String>> list() {
            return Mono.just(Map.of("result", "ok"));
        }
    }

    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void reactiveAppHasNoServletStack() throws Exception {
        assertThat(SpringBootVersion.getVersion()).isEqualTo(System.getProperty("expected.boot"));
        assertThat(ClassUtils.isPresent("org.springframework.web.servlet.DispatcherServlet",
                getClass().getClassLoader())).isFalse();
        assertThat(get("/visits").path("result").asString()).isEqualTo("ok");
    }

    @Test
    void advertisesTheReactiveCatalogOnGetAndHead() throws Exception {
        String discovery = "/.well-known/api-catalog";
        var uri = URI.create("http://127.0.0.1:" + port + discovery);
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15));
        var get = client.send(request.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(get.statusCode()).isEqualTo(200);
        var doc = JsonMapper.builder().build().readTree(get.body());
        assertThat(doc.at("/linkset/0/item/0/href").asString()).isEqualTo("https://care.example.org/visits");
        assertThat(doc.at("/linkset/1/service-desc/0/href").asString())
                .isEqualTo("https://care.example.org/docs/visits");
        var head = client.send(request.method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(head.statusCode()).isEqualTo(200);
        assertThat(head.body()).isEmpty();
        for (var response : java.util.List.of(get, head)) {
            assertThat(response.headers().firstValue("Link").orElseThrow())
                    .isEqualTo("<https://care.example.org/.well-known/api-catalog>; rel=\"api-catalog\"");
            assertThat(response.headers().firstValue("Content-Type").orElseThrow())
                    .startsWith("application/linkset+json").contains("profile=\"https://www.rfc-editor.org/info/rfc9727\"");
        }
    }

    @Test
    void customBasePathAndGroupLeaveOriginalIntact() throws Exception {
        String pointer = "/paths/~1visits/get/x-catalog/channel";
        JsonNode original = get("/docs");
        assertThat(original.path("openapi").asString()).startsWith("3.0.");
        assertThat(original.at(pointer).isMissingNode()).isTrue();
        assertThat(get("/docs/visits").at(pointer).asString()).isEqualTo("reactive");
        assertThat(get("/docs")).isEqualTo(original);
    }

    private JsonNode get(String path) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + path);
        var req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).GET().build();
        var res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).as("GET %s", path).isEqualTo(200);
        return JsonMapper.builder().build().readTree(res.body());
    }
}
