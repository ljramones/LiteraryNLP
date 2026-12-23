package org.dynamisengine.literarynlp.span;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import org.dynamisengine.literarynlp.contract.DigestDomain;
import org.dynamisengine.literarynlp.contract.Outcome;
import org.dynamisengine.literarynlp.contract.Status;
import org.dynamisengine.literarynlp.contract.TypedDigest;

/**
 * One immutable source item revision: its exact original bytes, decoded exactly once as strict UTF-8,
 * and the maps between byte, UTF-16, code-point and grapheme positions (K3, SRC-02). A leading UTF-8
 * byte-order mark is kept in the bytes and excluded from the text; no span may start or end inside it.
 * Line endings, combining marks, empty lines and every other character are preserved.
 */
public final class TextItem {
    private final String key;
    private final byte[] bytes;
    private final String text;
    private final int bom;
    private final TypedDigest revision;
    private final int[] byteAtUtf16;
    private final int[] cpByte;
    private final int[] cpUtf16;
    private final int[] graphemes;

    private TextItem(String key, byte[] bytes, String text, int bom) {
        this.key = key;
        this.bytes = bytes;
        this.text = text;
        this.bom = bom;
        this.revision = TypedDigest.of(DigestDomain.ITEM_CONTENT, bytes);
        this.byteAtUtf16 = new int[text.length() + 1];
        int b = bom;
        for (int i = 0; i < text.length(); i++) {
            byteAtUtf16[i] = b;
            char c = text.charAt(i);
            if (c < 0x80) {
                b += 1;
            } else if (c < 0x800) {
                b += 2;
            } else if (Character.isHighSurrogate(c)) {
                byteAtUtf16[++i] = -1;
                b += 4;
            } else {
                b += 3;
            }
        }
        byteAtUtf16[text.length()] = b;
        int cps = text.codePointCount(0, text.length());
        this.cpByte = new int[cps + 1];
        this.cpUtf16 = new int[cps + 1];
        int k = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (byteAtUtf16[i] >= 0) {
                cpByte[k] = byteAtUtf16[i];
                cpUtf16[k] = i;
                k++;
            }
        }
        this.graphemes = Graphemes.boundaries(text);
    }

    /** Decodes bytes as strict UTF-8; malformed input is refused with its first bad byte offset. */
    public static Outcome<TextItem> decode(String key, byte[] bytes) {
        Objects.requireNonNull(key, "key");
        byte[] copy = bytes.clone();
        int bom = copy.length >= 3 && (copy[0] & 0xFF) == 0xEF && (copy[1] & 0xFF) == 0xBB && (copy[2] & 0xFF) == 0xBF
                ? 3 : 0;
        CharsetDecoder d = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer in = ByteBuffer.wrap(copy, bom, copy.length - bom);
        CharBuffer out = CharBuffer.allocate(copy.length - bom + 1);
        CoderResult r = d.decode(in, out, true);
        if (r.isError()) {
            return Outcome.refused(Status.INVALID_INPUT, "item is not valid UTF-8 at byte " + in.position());
        }
        r = d.flush(out);
        if (r.isError()) {
            return Outcome.refused(Status.INVALID_INPUT, "item ends inside a UTF-8 sequence");
        }
        out.flip();
        return Outcome.complete(new TextItem(key, copy, out.toString(), bom));
    }

    /** Decodes a string's UTF-8 encoding; refuses unpaired surrogates rather than replacing them. */
    public static Outcome<TextItem> ofText(String key, String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(c)) {
                return Outcome.refused(Status.INVALID_INPUT, "unpaired surrogate at UTF-16 index " + i);
            }
        }
        return decode(key, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Logical item key. */
    public String key() {
        return key;
    }

    /** Typed digest of the exact bytes: the revision identity. */
    public TypedDigest revision() {
        return revision;
    }

    /** A copy of the original bytes. */
    public byte[] bytes() {
        return bytes.clone();
    }

    /** Number of original bytes. */
    public int byteLength() {
        return bytes.length;
    }

    /** Decoded text (without a leading byte-order mark). */
    public String text() {
        return text;
    }

    /** Bytes taken by a leading byte-order mark: 0 or 3. */
    public int bomLength() {
        return bom;
    }

    /** True when a byte offset falls on a code point boundary of the decoded text. */
    public boolean isCodePointBoundary(int byteOffset) {
        return utf16At(byteOffset) >= 0;
    }

    /** True when a byte offset falls on an extended grapheme cluster boundary. */
    public boolean isGraphemeBoundary(int byteOffset) {
        int u = utf16At(byteOffset);
        return u >= 0 && Arrays.binarySearch(graphemes, u) >= 0;
    }

    /** The UTF-16 index at a byte offset, or -1 when the offset is not a code point boundary. */
    public int utf16At(int byteOffset) {
        int i = Arrays.binarySearch(cpByte, byteOffset);
        return i < 0 ? -1 : cpUtf16[i];
    }

    /** The byte offset of a UTF-16 index; throws inside a surrogate pair or outside the text. */
    public int byteAt(int utf16Index) {
        if (utf16Index < 0 || utf16Index > text.length() || byteAtUtf16[utf16Index] < 0) {
            throw new IndexOutOfBoundsException("UTF-16 index " + utf16Index + " is not a code point boundary");
        }
        return byteAtUtf16[utf16Index];
    }

    /** The code point index at a byte offset, or -1 when not a code point boundary. */
    public int codePointAt(int byteOffset) {
        int i = Arrays.binarySearch(cpByte, byteOffset);
        return i < 0 ? -1 : i;
    }

    /** The byte offset of a code point index. */
    public int byteAtCodePoint(int codePointIndex) {
        if (codePointIndex < 0 || codePointIndex >= cpByte.length) {
            throw new IndexOutOfBoundsException("code point index " + codePointIndex);
        }
        return cpByte[codePointIndex];
    }

    /** The grapheme index at a byte offset, or -1 when not a grapheme boundary. */
    public int graphemeAt(int byteOffset) {
        int u = utf16At(byteOffset);
        return u < 0 ? -1 : Math.max(-1, Arrays.binarySearch(graphemes, u));
    }

    /** Grapheme boundaries as UTF-16 indices. */
    public int[] graphemeBoundaries() {
        return graphemes.clone();
    }

    /**
     * The exact text of a span after validating it: within the item, on code point boundaries, and
     * (when {@code display} is true, as for every quotation or display) on grapheme boundaries.
     */
    public Outcome<String> slice(ByteSpan span, boolean display) {
        if (span.end() > bytes.length || span.start() < bom) {
            return Outcome.refused(Status.INVALID_INPUT, "span " + span + " outside item of " + bytes.length + " bytes");
        }
        int s = utf16At(span.start());
        int e = utf16At(span.end());
        if (s < 0 || e < 0) {
            return Outcome.refused(Status.INVALID_INPUT, "span " + span + " splits a UTF-8 sequence");
        }
        if (display && (Arrays.binarySearch(graphemes, s) < 0 || Arrays.binarySearch(graphemes, e) < 0)) {
            return Outcome.refused(Status.INVALID_INPUT, "span " + span + " splits a user-perceived character");
        }
        return Outcome.complete(text.substring(s, e));
    }

    /** The UTF-16 range of a span, assuming it has been validated. */
    public int[] utf16Range(ByteSpan span) {
        return new int[] {utf16At(span.start()), utf16At(span.end())};
    }

    /** The byte span of a UTF-16 range. */
    public ByteSpan spanOfUtf16(int start, int end) {
        return new ByteSpan(byteAt(start), byteAt(end));
    }

    @Override
    public String toString() {
        return "TextItem[" + key + ", " + bytes.length + " bytes, " + revision.prefix(12) + "]";
    }
}
