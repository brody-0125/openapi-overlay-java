package io.overlay12;

import java.net.URI;
import java.util.List;

/** Immutable output. Action indexes are zero-based. */
public record OverlayResult(URI documentUri, URI overlayUri, String json, List<Report> reports) {
    public OverlayResult { reports = List.copyOf(reports); }
    public record Report(int index, String target, String description, int matches) {}
    public String yaml() { return Documents.write(Documents.read(json), true); }
    public List<Report> unmatched() { return reports.stream().filter(r -> r.matches == 0).toList(); }
}
