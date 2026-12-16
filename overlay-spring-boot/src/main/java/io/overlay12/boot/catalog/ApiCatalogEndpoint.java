package io.overlay12.boot.catalog;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import io.overlay12.catalog.ApiCatalog;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** MVC and WebFlux both route HEAD to a GET handler and suppress the body. */
@RestController
final class ApiCatalogEndpoint {
    private final byte[] body;
    private final String link;
    private final String etag;

    ApiCatalogEndpoint(ApiCatalog catalog) {
        body = catalog.json().getBytes(StandardCharsets.UTF_8);
        link = catalog.linkHeader();
        try {
            etag = "\"" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body)) + "\"";
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @GetMapping(path = ApiCatalog.PATH, produces = ApiCatalog.MEDIA_TYPE)
    public ResponseEntity<byte[]> catalog() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ApiCatalog.CONTENT_TYPE))
                .contentLength(body.length)
                .header(HttpHeaders.LINK, link)
                .eTag(etag)
                .body(body);
    }
}
