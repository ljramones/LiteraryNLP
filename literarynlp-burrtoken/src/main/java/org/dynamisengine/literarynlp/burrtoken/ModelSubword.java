package org.dynamisengine.literarynlp.burrtoken;

/**
 * One model token (subword) located in the text it was encoded from.
 *
 * <p>Byte offsets are exact: they come from BurrToken's raw token bytes laid end to end, which reproduce the text's
 * UTF-8 exactly. A byte-level BPE token may hold part of a character (a 4-byte emoji can be three tokens); its
 * UTF-16 span is then widened outward to whole code points and {@link #splitsCodePoint()} is set. All offsets are
 * half-open and relative to the start of the encoded text.
 *
 * @param index           position in the token sequence
 * @param tokenId         the model's token id
 * @param startUtf8       UTF-8 byte start, inclusive
 * @param endUtf8         UTF-8 byte end, exclusive
 * @param start           UTF-16 start, inclusive, moved back to the start of a split code point
 * @param end             UTF-16 end, exclusive, moved forward to the end of a split code point
 * @param splitsCodePoint true when either byte edge falls inside a code point's UTF-8 sequence
 * @param citable         true when both UTF-16 edges are valid citation boundaries in the encoded text (no split
 *                        code point, surrogate pair, CR LF pair or combining sequence), so the exact subword span
 *                        could be cited
 */
public record ModelSubword(int index, int tokenId, int startUtf8, int endUtf8, int start, int end,
                           boolean splitsCodePoint, boolean citable) {

    /** Rejects impossible offsets. */
    public ModelSubword {
        if (index < 0 || startUtf8 < 0 || endUtf8 < startUtf8 || start < 0 || end < start) {
            throw new IllegalArgumentException("malformed subword offsets");
        }
    }

    /** Length in UTF-8 bytes. */
    public int utf8Length() {
        return endUtf8 - startUtf8;
    }

    /**
     * The same subword with offsets moved by a base, for example to express a subword of a citation's text in the
     * offsets of its paragraph ({@code citation.start()}, {@code citation.startUtf8()}).
     *
     * @param utf16Base added to the UTF-16 offsets
     * @param utf8Base  added to the UTF-8 offsets
     */
    public ModelSubword shifted(int utf16Base, int utf8Base) {
        return new ModelSubword(index, tokenId, startUtf8 + utf8Base, endUtf8 + utf8Base, start + utf16Base,
                end + utf16Base, splitsCodePoint, citable);
    }
}
