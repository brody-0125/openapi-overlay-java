package io.overlay12;

import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;

/** RFC 3986 sections 5.2.2-5.2.4. URI.resolve loses the filename on query-only references. */
final class DocumentUris {
    private static final Pattern PARTS = Pattern.compile("^(?:([^:/?#]+):)?(?://([^/?#]*))?([^?#]*)(?:[?](.*))?$");

    static URI resolve(URI base, String ref) {
        if (base == null || !base.isAbsolute() || base.getRawFragment() != null) {
            throw new IllegalArgumentException("Expected an absolute, fragment-free retrieval URI: " + base);
        }
        URI uri = URI.create(ref);
        if (uri.getRawFragment() != null || !ref.equals(uri.toASCIIString()))
            throw new IllegalArgumentException("Expected a fragment-free URI reference: " + ref);
        var r = PARTS.matcher(ref);
        var b = PARTS.matcher(base.toASCIIString());
        if (!b.matches() || !r.matches())
            throw new IllegalArgumentException("Invalid retrieval URI: " + base);
        String scheme = r.group(1), auth = r.group(2), path = r.group(3), query = r.group(4);
        if (scheme == null) {
            scheme = b.group(1);
            if (auth == null) {
                auth = b.group(2);
                String original = b.group(3);
                if (path.isEmpty()) {
                    path = original;
                    if (query == null) query = b.group(4);
                } else if (!path.startsWith("/")) {
                    path = (auth != null && original.isEmpty() ? "/" :
                        original.substring(0, original.lastIndexOf('/') + 1)) + path;
                }
            }
        }
        return URI.create(scheme + ":" + (auth == null ? "" : "//" + auth)
            + clean(path) + (query == null ? "" : "?" + query));
    }

    private static String clean(String path) {
        var segments = new ArrayList<String>();
        for (String part : path.split("/", -1)) {
            if (part.equals("..")) {
                if (segments.size() > (path.startsWith("/") ? 1 : 0)) segments.remove(segments.size()-1);
            } else if (!part.equals(".")) segments.add(part);
        }
        if (path.endsWith("/.") || path.endsWith("/..")) segments.add("");
        return String.join("/", segments);
    }
}
