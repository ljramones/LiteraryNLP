package org.dynamisengine.literarynlp.scope;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.dynamisengine.literarynlp.contract.CanonicalJson;

/**
 * Optional extension members of a manifest or manifest item (F1, LIT-002A): every member a reader does
 * not define, kept with its exact JSON value and type. Copies are deep and immutable; object members
 * are held in canonical (UTF-16 code unit) order and array order is kept. The value model is the K1
 * model: {@code null}, booleans, integers within ±(2^53 − 1), strings, arrays and objects. Anything
 * else is refused rather than coerced. Messages never quote a member name or value, because an
 * extension can hold a spoiler.
 */
final class Extensions {
    /** No extensions. */
    static final Map<String, Object> NONE = Collections.unmodifiableMap(new TreeMap<>());

    private static final int MAX_DEPTH = 64;

    private Extensions() {
    }

    /** The members of a parsed record that {@code defined} does not name, deep-copied. */
    static Map<String, Object> unknown(Map<String, Object> record, Set<String> defined, String where) {
        TreeMap<String, Object> out = new TreeMap<>();
        for (Map.Entry<String, Object> e : record.entrySet()) {
            if (!defined.contains(e.getKey())) {
                out.put(e.getKey(), copy(e.getValue(), where, 1));
            }
        }
        return seal(out, where);
    }

    /** Validates and deep-copies caller-supplied extensions; a defined member name is refused. */
    static Map<String, Object> of(Map<String, Object> extensions, Set<String> defined, String where) {
        if (extensions == null || extensions.isEmpty()) {
            return NONE;
        }
        TreeMap<String, Object> out = new TreeMap<>();
        for (Map.Entry<String, Object> e : extensions.entrySet()) {
            if (e.getKey() == null) {
                throw new IllegalArgumentException(where + ": an extension member needs a name");
            }
            if (defined.contains(e.getKey())) {
                throw new IllegalArgumentException(where + ": a defined member cannot be given as an extension");
            }
            out.put(e.getKey(), copy(e.getValue(), where, 1));
        }
        return seal(out, where);
    }

    /** Number of extension members, counting nested object members and array elements once each. */
    static long size(Object v) {
        return switch (v) {
            case Map<?, ?> m -> m.values().stream().mapToLong(x -> 1 + size(x)).sum();
            case List<?> l -> l.stream().mapToLong(x -> 1 + size(x)).sum();
            case null, default -> 0;
        };
    }

    private static Map<String, Object> seal(TreeMap<String, Object> out, String where) {
        Object critical = out.get("critical");
        if (critical != null && !(critical instanceof List<?> l && l.isEmpty())) {
            // A non-empty critical list declares semantics this reader lacks (K8); readers refuse those first.
            throw new IllegalArgumentException(where + ": unsupported critical extension");
        }
        return out.isEmpty() ? NONE : Collections.unmodifiableMap(out);
    }

    private static Object copy(Object v, String where, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException(where + ": an extension value is nested more than " + MAX_DEPTH + " levels");
        }
        return switch (v) {
            case null -> null;
            case String s -> s;
            case Boolean b -> b;
            case Long l -> {
                if (l > CanonicalJson.MAX_SAFE_INTEGER || l < -CanonicalJson.MAX_SAFE_INTEGER) {
                    throw new IllegalArgumentException(where + ": an extension integer is outside ±(2^53 − 1)");
                }
                yield l;
            }
            case Map<?, ?> m -> {
                TreeMap<String, Object> o = new TreeMap<>();
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    if (!(e.getKey() instanceof String k)) {
                        throw new IllegalArgumentException(where + ": an extension object member needs a string name");
                    }
                    o.put(k, copy(e.getValue(), where, depth + 1));
                }
                yield Collections.unmodifiableMap(o);
            }
            case List<?> l -> {
                List<Object> o = new ArrayList<>(l.size());
                for (Object x : l) {
                    o.add(copy(x, where, depth + 1));
                }
                yield Collections.unmodifiableList(o);
            }
            default -> throw new IllegalArgumentException(where + ": an extension value of type "
                    + v.getClass().getSimpleName() + " is outside the canonical model (null, boolean, integer, string, "
                    + "array, object)");
        };
    }
}
