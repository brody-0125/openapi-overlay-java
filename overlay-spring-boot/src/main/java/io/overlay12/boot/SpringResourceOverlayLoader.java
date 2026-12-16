package io.overlay12.boot;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/** Default loader. May also be used as a fallback in custom location resolvers. */
public final class SpringResourceOverlayLoader implements OverlaySourceLoader {
    private final ResourceLoader resources;

    public SpringResourceOverlayLoader(ResourceLoader resources) {
        this.resources = resources;
    }

    @Override
    public Source load(String location) throws IOException {
        var resource = resources.getResource(location);
        String text = resource.getContentAsString(StandardCharsets.UTF_8);
        return new Source(retrievalUri(resource), text);
    }

    // Give a classpath file the same identity in an IDE, a plain classpath and a nested Boot JAR.
    private static URI retrievalUri(Resource resource) throws IOException {
        if (resource instanceof ClassPathResource cp) {
            try {
                return new URI("classpath", null, "/" + cp.getPath(), null);
            } catch (URISyntaxException ex) {
                throw new IOException("Invalid classpath resource " + cp.getPath(), ex);
            }
        }
        return resource.getURI();
    }
}
