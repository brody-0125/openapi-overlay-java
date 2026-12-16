package io.overlay12.internal.jsonpath;

import java.util.*;

/** Resolve a normalized path to its mutable parent and key before the first edit. */
public record Location(Object parent, Object key, Object value) {
    public static Location locate(Object root, JsonPath.Match match) {
        Object current = root, parent = null, key = null;
        for (var segment : Parser.parse(match.path)) {
            parent = current;
            var selector = segment.selectors.get(0);
            if (selector instanceof Ast.NameSelector n) {
                key = n.name;
                current = ((Map<?,?>)parent).get(key);
            } else {
                int index = Math.toIntExact(((Ast.IndexSelector) selector).index);
                key = index;
                current = ((List<?>)parent).get(index);
            }
        }
        return new Location(parent, key, current);
    }
}
