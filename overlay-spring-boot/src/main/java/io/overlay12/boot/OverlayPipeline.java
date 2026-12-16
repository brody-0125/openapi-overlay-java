package io.overlay12.boot;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.overlay12.CompiledOverlay;
import io.overlay12.OverlayProcessor;
import io.overlay12.OverlayResult;

import org.springframework.core.io.ResourceLoader;

/** Projects ordered, eagerly compiled Spring resources onto each input independently. */
public final class OverlayPipeline implements OverlayDocumentTransformer {
    private record Source(String location, CompiledOverlay overlay) {}

    public record Result(String document, List<OverlayResult> stages) {
        public Result {
            stages = List.copyOf(stages);
        }
    }

    private final List<Source> sources;
    private final OverlayProperties settings;

    public OverlayPipeline(OverlayProcessor processor, OverlayProperties settings, ResourceLoader loader)
            throws IOException {
        this(processor, settings, new SpringResourceOverlayLoader(loader));
    }

    public OverlayPipeline(OverlayProcessor processor, OverlayProperties settings, OverlaySourceLoader loader)
            throws IOException {
        this.settings = settings;
        var loaded = new ArrayList<Source>();
        for (String location : settings.locations()) {
            try {
                var source = loader.load(location);
                loaded.add(new Source(location, processor.compile(source.content(), source.retrievalUri())));
            } catch (IOException ex) {
                throw new IOException("Cannot read openapi.overlay.locations entry " + location, ex);
            } catch (IllegalArgumentException ex) {
                throw failure(location, ex);
            }
        }
        sources = List.copyOf(loaded);
    }

    @Override
    public boolean isConfigured() {
        return !sources.isEmpty();
    }

    /** Returns JSON for a configured pipeline, or the original string if no resources are configured. */
    @Override
    public String apply(String document) {
        return applyWithReport(document).document();
    }

    public Result applyWithReport(String document) {
        var stages = new ArrayList<OverlayResult>();
        for (var source : sources) {
            OverlayResult result;
            try {
                result = source.overlay().apply(settings.documentUri(), document);
            } catch (IllegalArgumentException ex) {
                throw failure(source.location(), ex);
            }
            if (settings.failOnUnmatchedTarget() && !result.unmatched().isEmpty()) {
                var first = result.unmatched().get(0);
                throw new IllegalArgumentException(source.location() + " actions[" + first.index()
                        + "] matched no nodes: " + first.target());
            }
            stages.add(result);
            document = result.json();
        }
        return new Result(document, stages);
    }

    private static IllegalArgumentException failure(String location, IllegalArgumentException error) {
        return new IllegalArgumentException("Overlay " + location + ": " + error.getMessage(), error);
    }
}
