package org.dynamisengine.literarynlp.source;

import java.util.Map;
import java.util.Objects;
import org.dynamisengine.literarynlp.json.Json;
import org.dynamisengine.literarynlp.json.JsonWritable;

/**
 * An exact, verifiable reference to a passage: one half-open span inside one paragraph.
 *
 * <p>Offsets are relative to the paragraph start and given in three units: UTF-16 code units
 * ({@code start}/{@code end}, the library's internal unit), Unicode code points and UTF-8 bytes.
 * {@code paragraphDigest} pins the paragraph revision the offsets were computed against; if the
 * paragraph changes, {@link Citations#verify} reports the citation as stale rather than re-anchoring
 * it silently. {@code text} is the cited passage itself, so a reader can check it by eye.
 *
 * @param documentId      document identifier
 * @param chapterId       chapter identifier
 * @param paragraphId     paragraph identifier
 * @param paragraphDigest digest of the paragraph text the offsets refer to
 * @param start           UTF-16 start, inclusive
 * @param end             UTF-16 end, exclusive
 * @param startCodePoint  code-point start, inclusive
 * @param endCodePoint    code-point end, exclusive
 * @param startUtf8       UTF-8 byte start, inclusive
 * @param endUtf8         UTF-8 byte end, exclusive
 * @param text            the exact cited text
 */
public record Citation(String documentId, String chapterId, String paragraphId, String paragraphDigest,
                       int start, int end, int startCodePoint, int endCodePoint, int startUtf8, int endUtf8,
                       String text) implements Comparable<Citation>, JsonWritable {

    /** Rejects structurally impossible citations; whether it matches a book is checked by {@link Citations}. */
    public Citation {
        Objects.requireNonNull(documentId, "documentId");
        Objects.requireNonNull(chapterId, "chapterId");
        Objects.requireNonNull(paragraphId, "paragraphId");
        Objects.requireNonNull(paragraphDigest, "paragraphDigest");
        Objects.requireNonNull(text, "text");
        if (start < 0 || end < start || startCodePoint < 0 || endCodePoint < startCodePoint
                || startUtf8 < 0 || endUtf8 < startUtf8) {
            throw new IllegalArgumentException("malformed citation offsets");
        }
    }

    /** JSON form with every unit spelled out; {@link #fromJson(Map)} reads it back. */
    @Override
    public Object toJson() {
        Map<String, Object> m = Json.obj();
        m.put("documentId", documentId);
        m.put("chapterId", chapterId);
        m.put("paragraphId", paragraphId);
        m.put("paragraphDigest", paragraphDigest);
        m.put("utf16", java.util.List.of(start, end));
        m.put("codePoints", java.util.List.of(startCodePoint, endCodePoint));
        m.put("utf8", java.util.List.of(startUtf8, endUtf8));
        m.put("text", text);
        return m;
    }

    /** Reads the form written by {@link #toJson()}. Structural checks only; verify against a book with {@link Citations#verify}. */
    public static Citation fromJson(Map<String, Object> m) {
        int[] u16 = pair(m, "utf16");
        int[] cp = pair(m, "codePoints");
        int[] u8 = pair(m, "utf8");
        return new Citation(Json.str(m, "documentId"), Json.str(m, "chapterId"), Json.str(m, "paragraphId"),
                Json.str(m, "paragraphDigest"), u16[0], u16[1], cp[0], cp[1], u8[0], u8[1], Json.str(m, "text"));
    }

    private static int[] pair(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (!(v instanceof java.util.List<?> list) || list.size() != 2
                || !(list.get(0) instanceof Long a) || !(list.get(1) instanceof Long b)) {
            throw new Json.JsonException("expected a two-integer array \"" + key + "\"");
        }
        return new int[] {Math.toIntExact(a), Math.toIntExact(b)};
    }

    /** Length in UTF-16 code units. */
    public int length() {
        return end - start;
    }

    /** A short human-readable locator such as {@code ch3.p2[17,25)}. */
    public String locator() {
        return paragraphId + "[" + start + "," + end + ")";
    }

    /**
     * Orders by document, paragraph id and offsets. This is a stable total order, not reading order:
     * use {@link Citations#readingOrder(Book)} to sort citations as they appear in a book.
     */
    @Override
    public int compareTo(Citation o) {
        int c = documentId.compareTo(o.documentId);
        if (c != 0) {
            return c;
        }
        c = paragraphId.compareTo(o.paragraphId);
        if (c != 0) {
            return c;
        }
        c = Integer.compare(start, o.start);
        return c != 0 ? c : Integer.compare(end, o.end);
    }
}
