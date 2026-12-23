package org.dynamisengine.literarynlp.contract;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * K1 canonical JSON, version {@value #VERSION}. One value has exactly one byte encoding:
 *
 * <ul>
 *   <li>UTF-8 without a byte-order mark and without insignificant whitespace;</li>
 *   <li>object members sorted by key, comparing keys as sequences of UTF-16 code units (as RFC 8785);
 *       duplicate keys are rejected when parsing;</li>
 *   <li>strings escape only the quotation mark, the backslash and the C0 controls ({@code \b \f \n \r \t} in short
 *       form, the rest as a six-character escape (backslash, u, 00 and two lowercase hex digits)); every other character, including U+2028,
 *       U+2029 and DEL, is written as its UTF-8 bytes. Strings are never normalised: prose keeps its
 *       original code points. Unpaired surrogates are rejected;</li>
 *   <li>numbers are integers in [-(2<sup>53</sup>-1), 2<sup>53</sup>-1] written in shortest decimal
 *       form; fractions, exponents, {@code -0} and leading zeros are rejected (put decimals in strings);</li>
 *   <li>{@code null} is a value distinct from an absent member; LiteraryNLP schemas omit absent members
 *       rather than writing {@code null} unless a schema says otherwise;</li>
 *   <li>bounded: see {@link Limits}. A parser checks lengths before it allocates.</li>
 * </ul>
 *
 * <p>The value model is {@code null}, {@link Boolean}, {@link Long}, {@link String}, {@link List} and
 * {@link Map} with {@link String} keys. {@link Integer} is accepted when writing. Parsed values are
 * unmodifiable; maps iterate in canonical key order.
 */
public final class CanonicalJson {

    /** Version of these rules; golden vectors in {@code fixtures/contracts/canonical-json.v1.json}. */
    public static final String VERSION = "literarynlp.canonical-json.v1";

    /** Largest integer magnitude: 2^53 - 1. */
    public static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;

    /** Size limits. */
    public record Limits(int maxDocumentBytes, int maxDepth, int maxStringChars, int maxKeyChars, int maxMembers,
                         int maxElements) {
        /** Defaults: 16 MiB document, depth 64, 4 Mi characters per string, 1024 per key, 65,536 members, 1 Mi elements. */
        public static final Limits DEFAULT = new Limits(16 * 1024 * 1024, 64, 4 * 1024 * 1024, 1024, 65_536,
                1024 * 1024);
        /**
         * For documents the library writes from its own results (reports, journals of a whole novel):
         * 1 GiB document, depth 64, 64 Mi characters per string, 1024 per key, 1 Mi members, 16 Mi elements.
         * Untrusted input is still parsed with {@link #DEFAULT}.
         */
        public static final Limits OUTPUT = new Limits(1 << 30, 64, 64 << 20, 1024, 1 << 20, 16 << 20);

        /** Validates the limits. */
        public Limits {
            if (maxDocumentBytes < 1 || maxDepth < 1 || maxStringChars < 0 || maxKeyChars < 1 || maxMembers < 0
                    || maxElements < 0) {
                throw new IllegalArgumentException("limits must be positive");
            }
        }
    }

    /** A value that cannot be written or bytes that cannot be read canonically. */
    public static final class CanonicalJsonException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final long offset;

        /** A failure at a byte offset, or -1 when not positional. */
        public CanonicalJsonException(String message, long offset) {
            super(offset >= 0 ? message + " at byte " + offset : message);
            this.offset = offset;
        }

        /** Byte offset of the failure, or -1. */
        public long offset() {
            return offset;
        }
    }

    private CanonicalJson() {
    }

    // ------------------------------------------------------------------------------------- writer

    /** The canonical UTF-8 bytes of a value. */
    public static byte[] write(Object value) {
        return write(value, Limits.DEFAULT);
    }

    /** The canonical UTF-8 bytes of a value, refusing anything beyond the limits. */
    public static byte[] write(Object value, Limits limits) {
        StringBuilder out = new StringBuilder();
        writeValue(out, value, limits, 0);
        byte[] bytes = out.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > limits.maxDocumentBytes()) {
            throw new CanonicalJsonException("document of " + bytes.length + " bytes exceeds the limit of "
                    + limits.maxDocumentBytes(), -1);
        }
        return bytes;
    }

    /** The canonical text of a value (the UTF-8 decoding of {@link #write(Object)}). */
    public static String writeString(Object value) {
        return new String(write(value), StandardCharsets.UTF_8);
    }

    private static void writeValue(StringBuilder out, Object value, Limits limits, int depth) {
        if (depth > limits.maxDepth()) {
            throw new CanonicalJsonException("nesting deeper than " + limits.maxDepth(), -1);
        }
        switch (value) {
            case null -> out.append("null");
            case Boolean b -> out.append(b ? "true" : "false");
            case Long l -> writeInteger(out, l);
            case Integer i -> writeInteger(out, i.longValue());
            case String s -> writeString(out, s, limits.maxStringChars());
            case Map<?, ?> m -> writeObject(out, m, limits, depth);
            case Collection<?> c when c.size() > 1 && !(c instanceof java.util.SequencedCollection<?>) ->
                    throw new CanonicalJsonException("a " + c.getClass().getName() + " has no defined order; an array "
                            + "needs a list or another sequenced collection", -1);
            case Collection<?> c -> writeArray(out, c, limits, depth);
            default -> throw new CanonicalJsonException("not a canonical JSON value: " + value.getClass().getName(), -1);
        }
    }

    private static void writeInteger(StringBuilder out, long v) {
        if (v > MAX_SAFE_INTEGER || v < -MAX_SAFE_INTEGER) {
            throw new CanonicalJsonException("integer " + v + " outside the safe range", -1);
        }
        out.append(v);
    }

    private static void writeObject(StringBuilder out, Map<?, ?> map, Limits limits, int depth) {
        if (map.size() > limits.maxMembers()) {
            throw new CanonicalJsonException("object with " + map.size() + " members exceeds the limit", -1);
        }
        TreeMap<String, Object> sorted = new TreeMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            if (!(e.getKey() instanceof String k)) {
                throw new CanonicalJsonException("object keys must be strings", -1);
            }
            if (k.length() > limits.maxKeyChars()) {
                throw new CanonicalJsonException("key longer than " + limits.maxKeyChars() + " characters", -1);
            }
            sorted.put(k, e.getValue());
        }
        out.append('{');
        boolean first = true;
        for (Map.Entry<String, Object> e : sorted.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeString(out, e.getKey(), limits.maxKeyChars());
            out.append(':');
            writeValue(out, e.getValue(), limits, depth + 1);
        }
        out.append('}');
    }

    private static void writeArray(StringBuilder out, Collection<?> list, Limits limits, int depth) {
        if (list.size() > limits.maxElements()) {
            throw new CanonicalJsonException("array with " + list.size() + " elements exceeds the limit", -1);
        }
        out.append('[');
        boolean first = true;
        for (Object v : list) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeValue(out, v, limits, depth + 1);
        }
        out.append(']');
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static void writeString(StringBuilder out, String s, int maxChars) {
        if (s.length() > maxChars) {
            throw new CanonicalJsonException("string longer than " + maxChars + " characters", -1);
        }
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= s.length() || !Character.isLowSurrogate(s.charAt(i + 1))) {
                    throw new CanonicalJsonException("unpaired surrogate at UTF-16 index " + i, -1);
                }
                out.append(c).append(s.charAt(++i));
                continue;
            }
            if (Character.isLowSurrogate(c)) {
                throw new CanonicalJsonException("unpaired surrogate at UTF-16 index " + i, -1);
            }
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append("\\u00").append(HEX[c >> 4]).append(HEX[c & 0xF]);
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    // ------------------------------------------------------------------------------------- reader

    /** Parses strict JSON (any whitespace allowed) under the canonical value rules. */
    public static Object parse(byte[] bytes) {
        return parse(bytes, Limits.DEFAULT);
    }

    /** Parses strict JSON under the canonical value rules and the given limits. */
    public static Object parse(byte[] bytes, Limits limits) {
        if (bytes.length > limits.maxDocumentBytes()) {
            throw new CanonicalJsonException("document of " + bytes.length + " bytes exceeds the limit of "
                    + limits.maxDocumentBytes(), -1);
        }
        String text = decodeStrict(bytes);
        Parser p = new Parser(text, bytes, limits);
        p.skipWhitespace();
        Object v = p.value(0);
        p.skipWhitespace();
        if (p.pos != text.length()) {
            throw p.error("trailing content");
        }
        return v;
    }

    /** Parses bytes that must already be canonical: re-encoding must reproduce them exactly. */
    public static Object parseCanonical(byte[] bytes) {
        return parseCanonical(bytes, Limits.DEFAULT);
    }

    /** Parses canonical bytes under the given limits. */
    public static Object parseCanonical(byte[] bytes, Limits limits) {
        Object v = parse(bytes, limits);
        byte[] again = write(v, limits);
        if (!java.util.Arrays.equals(bytes, again)) {
            int at = 0;
            while (at < bytes.length && at < again.length && bytes[at] == again[at]) {
                at++;
            }
            throw new CanonicalJsonException("input is valid JSON but not in canonical form", at);
        }
        return v;
    }

    // ------------------------------------------------------------------------------------- JSON Lines

    /**
     * Streams a sequence as JSON Lines (API-01, large results): one canonical value per line, each line
     * ended by {@code \n}. A canonical value never contains a raw line feed, because control characters are
     * escaped, so lines split unambiguously. Limits apply to each line, never to the whole stream, and
     * values are written one at a time, so the whole result is never held as one document.
     *
     * @return the number of lines written
     */
    public static long writeLines(Iterable<?> values, java.io.OutputStream out, Limits limits) throws java.io.IOException {
        long n = 0;
        for (Object v : values) {
            out.write(write(v, limits));
            out.write('\n');
            n++;
        }
        return n;
    }

    /** JSON Lines of {@code values} in memory, each line canonical under {@code limits}. */
    public static byte[] writeLines(Iterable<?> values, Limits limits) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            writeLines(values, out, limits);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /**
     * Parses JSON Lines in which every line must be canonical under {@code limits}. Every line, the last
     * included, must end with {@code \n}. Empty lines and a missing final line feed (a torn tail) are
     * refused, with the byte offset of the offending line.
     */
    public static List<Object> parseLines(byte[] bytes, Limits limits) {
        List<Object> out = new ArrayList<>();
        int start = 0;
        while (start < bytes.length) {
            int end = start;
            while (end < bytes.length && bytes[end] != '\n') {
                end++;
            }
            if (end == bytes.length) {
                throw new CanonicalJsonException("the last line has no line feed (torn or truncated stream)", start);
            }
            if (end == start) {
                throw new CanonicalJsonException("empty line", start);
            }
            if (end - start > limits.maxDocumentBytes()) {
                throw new CanonicalJsonException("line exceeds " + limits.maxDocumentBytes() + " bytes", start);
            }
            byte[] line = java.util.Arrays.copyOfRange(bytes, start, end);
            try {
                out.add(parseCanonical(line, limits));
            } catch (CanonicalJsonException e) {
                throw new CanonicalJsonException("line at byte " + start + ": " + e.getMessage(), start + e.offset());
            }
            start = end + 1;
        }
        return out;
    }

    /** Parses canonical bytes that must hold an object. */
    public static Map<String, Object> parseCanonicalObject(byte[] bytes) {
        Object v = parseCanonical(bytes);
        if (!(v instanceof Map<?, ?>)) {
            throw new CanonicalJsonException("expected an object", 0);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) v;
        return m;
    }

    /** Strict UTF-8 decoding: malformed or unmappable input and a byte-order mark are rejected. */
    public static String decodeStrict(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            throw new CanonicalJsonException("byte-order mark is not allowed", 0);
        }
        CharsetDecoder d = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            CharBuffer cb = d.decode(ByteBuffer.wrap(bytes));
            return cb.toString();
        } catch (CharacterCodingException e) {
            throw new CanonicalJsonException("malformed UTF-8", firstMalformed(bytes));
        }
    }

    private static long firstMalformed(byte[] bytes) {
        CharsetDecoder d = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer in = ByteBuffer.wrap(bytes);
        CharBuffer out = CharBuffer.allocate(bytes.length + 1);
        var r = d.decode(in, out, true);
        return r.isError() ? in.position() : -1;
    }

    private static final class Parser {
        private final String s;
        private final byte[] bytes;
        private final Limits limits;
        private int pos;

        Parser(String s, byte[] bytes, Limits limits) {
            this.s = s;
            this.bytes = bytes;
            this.limits = limits;
        }

        CanonicalJsonException error(String message) {
            return new CanonicalJsonException(message, byteOffset(pos));
        }

        private long byteOffset(int charIndex) {
            int end = Math.min(charIndex, s.length());
            if (end > 0 && end < s.length() && Character.isLowSurrogate(s.charAt(end))
                    && Character.isHighSurrogate(s.charAt(end - 1))) {
                end--;
            }
            long n = s.substring(0, end).getBytes(StandardCharsets.UTF_8).length;
            return Math.min(n, bytes.length);
        }

        void skipWhitespace() {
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
            if (depth > limits.maxDepth()) {
                throw error("nesting deeper than " + limits.maxDepth());
            }
            if (pos >= s.length()) {
                throw error("unexpected end of input");
            }
            char c = s.charAt(pos);
            return switch (c) {
                case '{' -> object(depth);
                case '[' -> array(depth);
                case '"' -> string(limits.maxStringChars());
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        yield number();
                    }
                    throw error("unexpected character");
                }
            };
        }

        private Object literal(String word, Object value) {
            if (!s.startsWith(word, pos)) {
                throw error("invalid literal");
            }
            pos += word.length();
            return value;
        }

        private Map<String, Object> object(int depth) {
            pos++;
            TreeMap<String, Object> map = new TreeMap<>();
            skipWhitespace();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return Collections.unmodifiableMap(map);
            }
            while (true) {
                skipWhitespace();
                if (pos >= s.length() || s.charAt(pos) != '"') {
                    throw error("expected a member name");
                }
                int keyAt = pos;
                String key = string(limits.maxKeyChars());
                if (map.containsKey(key)) {
                    pos = keyAt;
                    // The offset locates it; the name is not quoted, since a member name can be private (F1).
                    throw error("duplicate key");
                }
                skipWhitespace();
                if (pos >= s.length() || s.charAt(pos) != ':') {
                    throw error("expected ':'");
                }
                pos++;
                skipWhitespace();
                map.put(key, value(depth + 1));
                if (map.size() > limits.maxMembers()) {
                    throw error("object exceeds " + limits.maxMembers() + " members");
                }
                skipWhitespace();
                if (pos >= s.length()) {
                    throw error("unterminated object");
                }
                char c = s.charAt(pos++);
                if (c == '}') {
                    return Collections.unmodifiableMap(map);
                }
                if (c != ',') {
                    pos--;
                    throw error("expected ',' or '}'");
                }
            }
        }

        private List<Object> array(int depth) {
            pos++;
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return Collections.unmodifiableList(list);
            }
            while (true) {
                skipWhitespace();
                list.add(value(depth + 1));
                if (list.size() > limits.maxElements()) {
                    throw error("array exceeds " + limits.maxElements() + " elements");
                }
                skipWhitespace();
                if (pos >= s.length()) {
                    throw error("unterminated array");
                }
                char c = s.charAt(pos++);
                if (c == ']') {
                    return Collections.unmodifiableList(list);
                }
                if (c != ',') {
                    pos--;
                    throw error("expected ',' or ']'");
                }
            }
        }

        private String string(int maxChars) {
            pos++;
            StringBuilder b = new StringBuilder();
            while (true) {
                if (pos >= s.length()) {
                    throw error("unterminated string");
                }
                if (b.length() > maxChars) {
                    throw error("string longer than " + maxChars + " characters");
                }
                char c = s.charAt(pos);
                if (c == '"') {
                    pos++;
                    break;
                }
                if (c < 0x20) {
                    throw error("unescaped control character");
                }
                if (c == '\\') {
                    pos++;
                    if (pos >= s.length()) {
                        throw error("unterminated escape");
                    }
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"' -> b.append('"');
                        case '\\' -> b.append('\\');
                        case '/' -> b.append('/');
                        case 'b' -> b.append('\b');
                        case 'f' -> b.append('\f');
                        case 'n' -> b.append('\n');
                        case 'r' -> b.append('\r');
                        case 't' -> b.append('\t');
                        case 'u' -> b.append(hex4());
                        default -> {
                            pos -= 2;
                            throw error("invalid escape");
                        }
                    }
                    continue;
                }
                b.append(c);
                pos++;
            }
            String out = b.toString();
            for (int i = 0; i < out.length(); i++) {
                char c = out.charAt(i);
                if (Character.isHighSurrogate(c) && (i + 1 >= out.length() || !Character.isLowSurrogate(out.charAt(i + 1)))
                        || Character.isLowSurrogate(c) && (i == 0 || !Character.isHighSurrogate(out.charAt(i - 1)))) {
                    throw error("escaped unpaired surrogate");
                }
            }
            if (out.length() > maxChars) {
                throw error("string longer than " + maxChars + " characters");
            }
            return out;
        }

        private char hex4() {
            if (pos + 4 > s.length()) {
                throw error("truncated \\u escape");
            }
            int v = 0;
            for (int i = 0; i < 4; i++) {
                int d = Character.digit(s.charAt(pos + i), 16);
                if (d < 0) {
                    throw error("invalid \\u escape");
                }
                v = v * 16 + d;
            }
            pos += 4;
            return (char) v;
        }

        private Long number() {
            int start = pos;
            if (s.charAt(pos) == '-') {
                pos++;
            }
            int digitsStart = pos;
            while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') {
                pos++;
            }
            if (pos == digitsStart) {
                throw error("expected digits");
            }
            if (pos < s.length() && (s.charAt(pos) == '.' || s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                pos = start;
                throw error("fractions and exponents are not canonical; use a string");
            }
            String token = s.substring(start, pos);
            if (s.charAt(digitsStart) == '0' && pos - digitsStart > 1) {
                pos = start;
                throw error("leading zero");
            }
            if (token.equals("-0")) {
                pos = start;
                throw error("negative zero");
            }
            if (pos - digitsStart > 16) {
                pos = start;
                throw error("integer outside the safe range");
            }
            long v = Long.parseLong(token);
            if (v > MAX_SAFE_INTEGER || v < -MAX_SAFE_INTEGER) {
                pos = start;
                throw error("integer outside the safe range");
            }
            return v;
        }
    }
}
