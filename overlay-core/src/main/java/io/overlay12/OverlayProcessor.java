package io.overlay12;

import io.overlay12.internal.jsonpath.Location;
import java.net.URI;
import java.util.*;
import static io.overlay12.Documents.*;

/** Stateless processor. Documents are supplied by the caller. No URI is dereferenced. */
public final class OverlayProcessor {
    public static final URI DEFAULT_SOURCE = URI.create("memory:/openapi.yaml");
    public static final URI DEFAULT_OVERLAY = URI.create("memory:/overlay.yaml");

    public void validate(String overlay, URI retrieval) {
        compile(overlay, retrieval);
    }

    /** Validate the overlay and compile all selectors once, for repeated independent applications. */
    public CompiledOverlay compile(String overlay, URI retrieval) {
        return new CompiledOverlay(OverlayPlan.parse(overlay, retrieval));
    }

    public OverlayResult apply(String openApi, String overlay) {
        return apply(Map.of(DEFAULT_SOURCE,openApi),DEFAULT_OVERLAY,overlay);
    }

    /** Each map key is an absolute retrieval URI. An overlay without extends needs one candidate. */
    public OverlayResult apply(Map<URI,String> candidates, URI retrieval, String overlay) {
        return compile(overlay, retrieval).apply(candidates);
    }

    static OverlayResult transform(Map<URI,String> candidates, OverlayPlan plan) {
        Map<String,Object> doc = null;
        URI selected = null;
        for (var candidate : candidates.entrySet()) {
            var current = read(candidate.getValue());
            URI location = DocumentUris.resolve(candidate.getKey(),"");
            URI identity = current.containsKey("$self")
                ? DocumentUris.resolve(location,OverlayPlan.string(current,"$self")) : location;
            if (plan.target() == null || plan.target().equals(identity) || plan.target().equals(location)) {
                if (doc != null) throw new IllegalArgumentException("Ambiguous target: " + plan.target());
                selected = candidate.getKey();
                doc = current;
            }
        }
        if (doc == null) throw new IllegalArgumentException("Unresolved target: " + plan.target());
        var reports = new ArrayList<OverlayResult.Report>();
        for (var a : plan.actions()) {
            int index = reports.size();
            try {
                int matches = execute(doc,a);
                reports.add(new OverlayResult.Report(index,a.target().expression(),a.description(),matches));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("actions[" + index + "] " + a.target().expression()
                    + ": " + e.getMessage(), e);
            }
        }
        return new OverlayResult(selected,plan.base(),write(doc,false),reports);
    }

    private static int execute(Map<String,Object> root, OverlayPlan.Action action) {
        var matches = action.target().queryNodes(root);
        if (matches.isEmpty()) return 0;
        var unique = new LinkedHashMap<String,Location>();
        for (var match : matches)
            unique.computeIfAbsent(match.path, p -> Location.locate(root,match));
        if (action.remove()) {
            remove(unique.values());
        } else if (action.hasUpdate() != (action.copy() != null)) {
            // Section 4.5.4: update and copy each have no impact if the other is present.
            Object source = action.update();
            if (action.copy() != null) {
                var found = action.copy().query(root);
                if (found.size() != 1) throw new IllegalArgumentException("copy must select exactly one node");
                source = cloneValue(found.get(0));
            }
            var kind = kind(matches.get(0).value);
            for (var location : unique.values()) {
                if (kind(location.value()) != kind) throw new IllegalArgumentException("Mixed target kinds");
                mergeAt(location,source);
            }
        }
        return unique.size();
    }

    private enum Kind { OBJECT, ARRAY, PRIMITIVE }
    private static Kind kind(Object obj) {
        return obj instanceof Map ? Kind.OBJECT : obj instanceof List ? Kind.ARRAY : Kind.PRIMITIVE;
    }

    @SuppressWarnings("unchecked")
    private static void mergeAt(Location location, Object source) {
        Object target = location.value();
        if (target instanceof List<?> && !(source instanceof List<?>)) {
            ((List<Object>)target).add(cloneValue(source));
        } else if (kind(target) == Kind.PRIMITIVE) {
            Object replacement = merge(target,source);
            if (location.parent() instanceof List<?> l)
                ((List<Object>)l).set((Integer)location.key(),replacement);
            else object(location.parent(),"parent").put((String)location.key(),replacement);
        } else merge(target,source);
    }

    @SuppressWarnings("unchecked")
    private static Object merge(Object old, Object patch) {
        if (kind(old) != kind(patch)) throw new IllegalArgumentException(
            "Cannot merge " + kind(patch) + " into " + kind(old));
        if (old instanceof Map<?,?>) {
            var target = object(old,"target");
            object(patch,"patch").forEach((k,v) -> target.put(k,
                target.containsKey(k) ? merge(target.get(k),v) : cloneValue(v)));
        } else if (old instanceof List<?>) {
            ((List<Object>)old).addAll((List<?>)cloneValue(patch));
        } else return patch;
        return old;
    }

    private static void remove(Collection<Location> locations) {
        // Distinct arrays can have equal contents. Group by identity and avoid shifting later indexes.
        var indices = new IdentityHashMap<List<?>,TreeSet<Integer>>();
        for (var loc : locations) {
            if (loc.parent() instanceof List<?> list)
                indices.computeIfAbsent(list,k -> new TreeSet<>()).add((Integer)loc.key());
            else if (loc.parent() instanceof Map<?,?> map) map.remove(loc.key());
            else throw new IllegalArgumentException("Cannot remove the document root");
        }
        indices.forEach((list,set) -> set.descendingSet().forEach(i -> list.remove(i.intValue())));
    }
}
