package example.catalog;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import io.overlay12.catalog.ApiCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** An HTTPS publisher with neither Springdoc nor the Overlay engine on its runtime classpath. */
@SpringBootTest(classes = CatalogHttpsTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "openapi.catalog.enabled=true"})
class CatalogHttpsTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(Services.class)
    static class App {
        @Bean
        ApiCatalog clinic() {
            return ApiCatalog.builder(URI.create("https://clinic.example.org")).item("/hours", "Opening hours").build();
        }
    }

    @RestController
    static class Services {
        @GetMapping("/hours")
        String hours() {
            return "09:00-17:00";
        }
    }

    @LocalServerPort int port;
    private static SSLContext tls;

    @DynamicPropertySource
    static void localCertificate(DynamicPropertyRegistry properties) throws Exception {
        var folder = Files.createTempDirectory(Files.createDirectories(Path.of("build", "tmp")), "https-");
        var store = folder.resolve("server.p12").toAbsolutePath();
        folder.toFile().deleteOnExit();
        store.toFile().deleteOnExit();
        // Generate a single-use certificate with the JDK. Only this test client trusts it.
        String password = UUID.randomUUID().toString();
        String binary = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        var command = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", binary).toString(),
                "-genkeypair", "-alias", "local", "-keyalg", "EC", "-groupname", "secp256r1", "-validity", "1",
                "-dname", "CN=localhost", "-ext", "SAN=ip:127.0.0.1,dns:localhost", "-storetype", "PKCS12",
                "-keystore", store.toString(), "-storepass:env", "LOCAL_TLS_TEST_PASSWORD", "-noprompt");
        command.environment().put("LOCAL_TLS_TEST_PASSWORD", password);
        var tool = command.inheritIO().start();
        if (!tool.waitFor(30, TimeUnit.SECONDS) || tool.exitValue() != 0) {
            tool.destroyForcibly();
            throw new IllegalStateException("Failed to generate the local test certificate");
        }
        var keys = KeyStore.getInstance(store.toFile(), password.toCharArray());
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(keys);
        tls = SSLContext.getInstance("TLS");
        tls.init(null, trust.getTrustManagers(), null);
        properties.add("server.ssl.enabled", () -> true);
        properties.add("server.ssl.key-store", () -> store.toUri().toASCIIString());
        properties.add("server.ssl.key-store-type", () -> "PKCS12");
        properties.add("server.ssl.key-store-password", () -> password);
    }

    @Test
    void publishesOnlyTheConfiguredItemsOverHttps() throws Exception {
        for (String name : new String[]{"io.overlay12.OverlayProcessor", "org.springdoc.core.models.GroupedOpenApi"}) {
            assertThat(ClassUtils.isPresent(name, getClass().getClassLoader())).as(name).isFalse();
        }
        var client = HttpClient.newBuilder().sslContext(tls).connectTimeout(Duration.ofSeconds(10)).build();
        var uri = URI.create("https://127.0.0.1:" + port + "/.well-known/api-catalog");
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15));
        var head = client.send(request.method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(head.sslSession()).isPresent();
        assertThat(head.statusCode()).isEqualTo(200);
        assertThat(head.body()).isEmpty();
        assertThat(head.headers().firstValue("Link").orElseThrow())
                .isEqualTo("<https://clinic.example.org/.well-known/api-catalog>; rel=\"api-catalog\"");
        var get = client.send(request.header("Accept", "application/linkset+json").GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(get.statusCode()).isEqualTo(200);
        assertThat(get.headers().firstValue("Content-Type").orElseThrow())
                .startsWith("application/linkset+json").contains("profile=\"https://www.rfc-editor.org/info/rfc9727\"");
        var set = JsonMapper.builder().build().readTree(get.body()).get("linkset");
        assertThat(set.size()).isEqualTo(1);
        assertThat(set.at("/0/item/0/href").asString()).isEqualTo("https://clinic.example.org/hours");
        var hours = client.send(HttpRequest.newBuilder(uri.resolve("/hours")).timeout(Duration.ofSeconds(15)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(hours.body()).isEqualTo("09:00-17:00");
    }
}
