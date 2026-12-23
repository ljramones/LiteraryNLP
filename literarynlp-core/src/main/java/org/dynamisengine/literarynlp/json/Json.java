package org.dynamisengine.literarynlp.json;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small, strict JSON reader and deterministic writer with no dependencies.
 *
 * <p>Values are plain Java objects: {@link Map} (insertion-ordered), {@link List}, {@link String},
 * {@link Long} or {@link BigDecimal} for numbers, {@link Boolean} and {@code null}. The writer emits
 * maps in insertion order, never escapes non-ASCII characters (output is UTF-8) and escapes only
 * what JSON requires plus U+2028 and U+2029, so the same value always produces the same bytes.
 */
public final class Json {
    private Json() {
    }

    // ------------------------------------------------------------------ reading

    /** Parses one JSON value; trailing non-whitespace is an error. */
    public static Object parse(String text) {
        Parser p = new Parser(text);
        p.skipSpace();
        Object value = p.value(0);
        p.skipSpace();
        if (p.pos != text.length()) {
            throw p.error("unexpected trailing content");
        }
        return value;
    }

    /** Parses a JSON object. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object v = parse(text);
        if (!(v instanceof Map<?, ?>)) {
            throw new JsonException("expected a JSON object");
        }
        return (Map<String, Object>) v;
    }

    /** Thrown for malformed JSON or a value of the wrong shape. */
    public static final class JsonException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        /** Creates the exception. */
        public JsonException(String message) {
            super(message);
        }
    }

    private static final class Parser {
        private static final int MAX_DEPTH = 256;
        private final String s;
        private int pos;

        Parser(String s) {
            this.s = s;
        }

        JsonException error(String message) {
            return new JsonException(message + " at character " + pos);
        }

        void skipSpace() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        Object value(int depth) {
            if (depth > MAX_DEPTH) {
                throw error("nesting too deep");
            }
            if (pos >= s.length()) {
                throw error("unexpected end of input");
            }
            char c = s.charAt(pos);
            return switch (c) {
                case '{' -> object(depth);
                case '[' -> array(depth);
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        yield number();
                    }
                    throw error("unexpected character '" + c + "'");
                }
            };
        }

        Object literal(String word, Object value) {
            if (!s.startsWith(word, pos)) {
                throw error("expected " + word);
            }
            pos += word.length();
            return value;
        }

        Map<String, Object> object(int depth) {
            pos++;
            Map<String, Object> map = new LinkedHashMap<>();
            skipSpace();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != '"') {
                    throw error("expected a string key");
                }
                String key = string();
                skipSpace();
                if (pos >= s.length() || s.charAt(pos) != ':') {
                    throw error("expected ':'");
                }
                pos++;
                skipSpace();
                if (map.containsKey(key)) {
                    throw error("duplicate key \"" + key + "\"");
                }
                map.put(key, value(depth + 1));
                skipSpace();
                if (pos >= s.length()) {
                    throw error("unterminated object");
                }
                char c = s.charAt(pos++);
                if (c == '}') {
                    return map;
                }
                if (c != ',') {
                    throw error("expected ',' or '}'");
                }
            }
        }

        List<Object> array(int depth) {
            pos++;
            List<Object> list = new ArrayList<>();
            skipSpace();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                skipSpace();
                list.add(value(depth + 1));
                skipSpace();
                if (pos >= s.length()) {
                    throw error("unterminated array");
                }
                char c = s.charAt(pos++);
                if (c == ']') {
                    return list;
                }
                if (c != ',') {
                    throw error("expected ',' or ']'");
                }
            }
        }

        String string() {
            pos++;
            StringBuilder out = new StringBuilder();
            while (true) {
                if (pos >= s.length()) {
                    throw error("unterminated string");
                }
                char c = s.charAt(pos++);
                if (c == '"') {
                    return out.toString();
                }
                if (c < 0x20) {
                    throw error("unescaped control character in string");
                }
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                if (pos >= s.length()) {
                    throw error("unterminated escape");
                }
                char e = s.charAt(pos++);
                switch (e) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (pos + 4 > s.length()) {
                            throw error("short \\u escape");
                        }
                        try {
                            out.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw error("bad \\u escape");
                        }
                        pos += 4;
                    }
                    default -> throw error("unknown escape \\" + e);
                }
            }
        }

        Object number() {
            int start = pos;
            if (s.charAt(pos) == '-') {
                pos++;
            }
            boolean fraction = false;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    fraction = true;
                    pos++;
                } else {
                    break;
                }
            }
            String token = s.substring(start, pos);
            try {
                if (!fraction) {
                    return Long.parseLong(token);
                }
                return new BigDecimal(token);
            } catch (NumberFormatException ex) {
                throw error("bad number " + token);
            }
        }
    }

    // ------------------------------------------------------------------ writing

    /** Writes a value compactly on one line. */
    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(out, value, -1, 0);
        return out.toString();
    }

    /** Writes a value with two-space indentation and a trailing newline. */
    public static String writePretty(Object value) {
        StringBuilder out = new StringBuilder();
        write(out, value, 2, 0);
        return out.append('\n').toString();
    }

    private static void write(StringBuilder out, Object value, int indent, int level) {
        switch (value) {
            case null -> out.append("null");
            case String str -> quote(out, str);
            case Boolean b -> out.append(b.booleanValue());
            case Integer i -> out.append(i.intValue());
            case Long l -> out.append(l.longValue());
            case BigDecimal d -> out.append(d.toPlainString());
            case Double d -> out.append(formatDouble(d));
            case Float f -> out.append(formatDouble(f.doubleValue()));
            case Enum<?> e -> quote(out, e.name());
            case JsonWritable w -> write(out, w.toJson(), indent, level);
            case Map<?, ?> map -> writeMap(out, map, indent, level);
            case Collection<?> list -> writeList(out, list, indent, level);
            case Object[] array -> writeList(out, List.of(array), indent, level);
            default -> throw new JsonException("cannot write " + value.getClass().getName());
        }
    }

    private static String formatDouble(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            throw new JsonException("cannot write non-finite number");
        }
        if (d == Math.rint(d) && Math.abs(d) < 1e15) {
            return Long.toString((long) d);
        }
        return BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }

    private static void writeMap(StringBuilder out, Map<?, ?> map, int indent, int level) {
        if (map.isEmpty()) {
            out.append("{}");
            return;
        }
        out.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> e : map.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            newline(out, indent, level + 1);
            quote(out, String.valueOf(e.getKey()));
            out.append(indent >= 0 ? ": " : ":");
            write(out, e.getValue(), indent, level + 1);
        }
        newline(out, indent, level);
        out.append('}');
    }

    private static void writeList(StringBuilder out, Collection<?> list, int indent, int level) {
        if (list.isEmpty()) {
            out.append("[]");
            return;
        }
        boolean scalars = list.stream().allMatch(v -> v == null || v instanceof String || v instanceof Number
                || v instanceof Boolean || v instanceof Enum<?>);
        out.append('[');
        boolean first = true;
        for (Object v : list) {
            if (!first) {
                out.append(scalars && indent >= 0 ? ", " : ",");
            }
            first = false;
            if (!scalars) {
                newline(out, indent, level + 1);
            }
            write(out, v, indent, level + 1);
        }
        if (!scalars) {
            newline(out, indent, level);
        }
        out.append(']');
    }

    private static void newline(StringBuilder out, int indent, int level) {
        if (indent < 0) {
            return;
        }
        out.append('\n');
        out.append(" ".repeat(indent * level));
    }

    private static void quote(StringBuilder out, String s) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    // ------------------------------------------------------------------ typed access helpers

    /** Reads a required string member. */
    public static String str(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (!(v instanceof String s)) {
            throw new JsonException("expected string member \"" + key + "\"");
        }
        return s;
    }

    /** Reads an optional string member, or {@code fallback}. */
    public static String str(Map<String, Object> map, String key, String fallback) {
        Object v = map.get(key);
        if (v == null) {
            return fallback;
        }
        if (!(v instanceof String s)) {
            throw new JsonException("expected string member \"" + key + "\"");
        }
        return s;
    }

    /** Reads a required integer member. */
    public static int integer(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (!(v instanceof Long l) || l > Integer.MAX_VALUE || l < Integer.MIN_VALUE) {
            throw new JsonException("expected integer member \"" + key + "\"");
        }
        return l.intValue();
    }

    /** Reads an optional integer member, or {@code fallback}. */
    public static int integer(Map<String, Object> map, String key, int fallback) {
        return map.get(key) == null ? fallback : integer(map, key);
    }

    /** Reads an optional boolean member, or {@code fallback}. */
    public static boolean bool(Map<String, Object> map, String key, boolean fallback) {
        Object v = map.get(key);
        if (v == null) {
            return fallback;
        }
        if (!(v instanceof Boolean b)) {
            throw new JsonException("expected boolean member \"" + key + "\"");
        }
        return b;
    }

    /** Reads an optional array member as a list of objects (empty when absent). */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> objects(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return List.of();
        }
        if (!(v instanceof List<?> list)) {
            throw new JsonException("expected array member \"" + key + "\"");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map<?, ?>)) {
                throw new JsonException("expected objects in \"" + key + "\"");
            }
            out.add((Map<String, Object>) o);
        }
        return out;
    }

    /** Reads an optional array member as strings (empty when absent); JSON nulls are kept as {@code null}. */
    public static List<String> strings(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return List.of();
        }
        if (!(v instanceof List<?> list)) {
            throw new JsonException("expected array member \"" + key + "\"");
        }
        List<String> out = new ArrayList<>();
        for (Object o : list) {
            if (o != null && !(o instanceof String)) {
                throw new JsonException("expected strings in \"" + key + "\"");
            }
            out.add((String) o);
        }
        return out;
    }

    /** Reads an optional nested object (empty map when absent). */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return Map.of();
        }
        if (!(v instanceof Map<?, ?>)) {
            throw new JsonException("expected object member \"" + key + "\"");
        }
        return (Map<String, Object>) v;
    }

    /** Casts a parsed value to a JSON object, or fails with a clear message. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object value) {
        if (value instanceof Map<?, ?> m) {
            return (Map<String, Object>) m;
        }
        throw new JsonException("expected a JSON object, found " + (value == null ? "null" : value.getClass().getSimpleName()));
    }

    /** Starts an insertion-ordered map for writing. */
    public static Map<String, Object> obj() {
        return new LinkedHashMap<>();
    }

    /**
     * A deeply unmodifiable copy of a JSON-shaped map: nested maps keep their insertion order and
     * nested maps and lists become unmodifiable. Other values are shared as they are.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> frozen(Map<String, Object> map) {
        return (Map<String, Object>) frozenValue(map);
    }

    private static Object frozenValue(Object value) {
        if (value instanceof Map<?, ?> m) {
            Map<String, Object> copy = new LinkedHashMap<>();
            m.forEach((k, v) -> copy.put(String.valueOf(k), frozenValue(v)));
            return java.util.Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> l) {
            List<Object> copy = new java.util.ArrayList<>(l.size());
            l.forEach(v -> copy.add(frozenValue(v)));
            return java.util.Collections.unmodifiableList(copy);
        }
        return value;
    }
}
