package io.overlay12;

import io.overlay12.internal.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.util.*;
import static io.overlay12.Documents.object;

record OverlayPlan(URI base, URI target, List<Action> actions) {
    record Action(JsonPath target, String description, boolean remove, boolean hasUpdate,
                  Object update, JsonPath copy) {}

    static OverlayPlan parse(String text, URI retrieval) {
        var root = Documents.read(text);
        fields(root, "overlay info actions components $self extends");
        if (!string(root,"overlay").matches("1[.]2[.][0-9]+"))
            throw new IllegalArgumentException("Expected overlay 1.2.x");
        var info = object(root.get("info"), "info");
        fields(info,"title version description");
        string(info,"title");
        string(info,"version");
        URI base = DocumentUris.resolve(retrieval, root.containsKey("$self") ? string(root,"$self") : "");
        URI target = root.containsKey("extends") ? DocumentUris.resolve(base, string(root,"extends")) : null;
        var components = object(root.getOrDefault("components", Map.of()), "components");
        fields(components,"actions");
        var definitions = object(components.getOrDefault("actions", Map.of()), "components.actions");
        var templates = new HashMap<String,Map<String,Object>>();
        definitions.forEach((key,value) -> {
            var reusable = object(value, key);
            fields(reusable, "description fields");
            var body = object(reusable.getOrDefault("fields", Map.of()), "fields");
            fields(body,"description update remove copy");
            try {
                check(body);
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("components.actions[" + key + "].fields: " + ex.getMessage(), ex);
            }
            templates.put(key, body);
        });
        if (!(root.get("actions") instanceof List<?> list) || list.isEmpty())
            throw new IllegalArgumentException("actions must be a non-empty array");
        var actions = new ArrayList<Action>();
        var seen = new HashSet<>();
        for (Object item : list) {
            try {
                if (!seen.add(equalityKey(item))) throw new IllegalArgumentException("Duplicate action");
                var entry = object(item,"action");
                JsonPath path = JsonPath.parse(string(entry,"target"));
                var body = entry;
                if (entry.containsKey("$ref")) {
                    fields(entry, "target $ref description");
                    String ref = string(entry,"$ref");
                    String prefix = "/components/actions/";
                    URI reference = URI.create(ref);
                    String fragment = reference.getFragment();
                    if (reference.isAbsolute() || fragment == null || !fragment.startsWith(prefix)
                            || !base.equals(DocumentUris.resolve(base, ref.substring(0, ref.indexOf('#')))))
                        throw new IllegalArgumentException("Expected local action reference: " + ref);
                    String token = fragment.substring(prefix.length());
                    if (!token.matches("(?s)(?:[^~/]|~[01])*"))
                        throw new IllegalArgumentException("Invalid JSON Pointer token: " + token);
                    body = templates.get(token.replace("~1","/").replace("~0","~"));
                    if (body == null) throw new IllegalArgumentException("Unknown action: " + ref);
                } else fields(entry, "target description update remove copy");
                JsonPath copy = check(body);
                actions.add(new Action(path, (String)entry.getOrDefault("description",body.get("description")),
                    Boolean.TRUE.equals(body.get("remove")),body.containsKey("update"),body.get("update"),copy));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("actions[" + actions.size() + "]: " + e.getMessage(),e);
            }
        }
        return new OverlayPlan(base,target,List.copyOf(actions));
    }

    private static Object equalityKey(Object value) {
        if (value instanceof Map<?, ?> map) {
            var fields = new HashMap<>();
            map.forEach((key, item) -> fields.put(key, equalityKey(item)));
            return fields;
        }
        if (value instanceof List<?> list) return list.stream().map(OverlayPlan::equalityKey).toList();
        // Only normalize the comparison key. The original value still drives the update.
        if (value instanceof BigDecimal decimal) return DecimalKey.of(decimal);
        if (value instanceof BigInteger integer) return DecimalKey.of(new BigDecimal(integer));
        if (value instanceof Integer || value instanceof Long)
            return DecimalKey.of(BigDecimal.valueOf(((Number) value).longValue()));
        return value;
    }

    private record DecimalKey(String coefficient, long scale) {
        static DecimalKey of(BigDecimal decimal) {
            if (decimal.signum() == 0) return new DecimalKey("0", 0);
            String digits = decimal.unscaledValue().toString();
            int end = digits.length();
            while (digits.charAt(end - 1) == '0') end--;
            return new DecimalKey(digits.substring(0, end), (long) decimal.scale() - (digits.length() - end));
        }
    }

    private static JsonPath check(Map<String,Object> m) {
        if (m.containsKey("remove") && !(m.get("remove") instanceof Boolean))
            throw new IllegalArgumentException("remove must be a boolean");
        return m.containsKey("copy") ? JsonPath.parse(string(m,"copy")) : null;
    }

    static String string(Map<String,Object> map, String name) {
        if (map.get(name) instanceof String s) return s;
        throw new IllegalArgumentException(name + " must be a string");
    }

    private static void fields(Map<String,Object> m, String names) {
        var allowed = Set.of(names.split(" "));
        for (String key : m.keySet())
            if (!allowed.contains(key) && !key.startsWith("x-"))
                throw new IllegalArgumentException("Unexpected field: " + key);
        if (m.containsKey("description")) string(m,"description");
    }
}
