package org.dynamisengine.literarynlp.span;

import java.nio.charset.StandardCharsets;

/**
 * The size of a piece of text in every unit LiteraryNLP reports.
 *
 * @param utf8Bytes  UTF-8 bytes
 * @param utf16Units Java {@code char}s
 * @param codePoints Unicode scalar values
 * @param graphemes  extended grapheme clusters
 */
public record Units(int utf8Bytes, int utf16Units, int codePoints, int graphemes) {

    /** Measures a string. */
    public static Units of(String text) {
        return new Units(text.getBytes(StandardCharsets.UTF_8).length, text.length(),
                text.codePointCount(0, text.length()), Graphemes.count(text));
    }
}
