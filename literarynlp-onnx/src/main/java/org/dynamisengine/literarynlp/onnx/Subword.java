package org.dynamisengine.literarynlp.onnx;

import java.util.Objects;

/**
 * One model subword: a WordPiece vocabulary entry the network sees, traced back to the text it came
 * from.
 *
 * <p>A subword is neither a document offset nor a linguistic token. Its span is a pair of UTF-16
 * indices into the exact string that was encoded, as Hugging Face {@code tokenizers} reports it
 * (converted from code points): the span runs from the first to the last source character that
 * survived normalisation, so a stripped accent written as a separate combining mark ({@code e}
 * followed by U+0308) lies just outside the span, and several subwords may share one span (a Hangul
 * syllable decomposes into jamo). Use {@link Encoding#citeSubword} to turn a span into a
 * {@code Citation} on valid boundaries. Linguistic tokens live in the core {@code text} package.
 *
 * @param id      vocabulary id
 * @param piece   vocabulary entry, with the {@code ##} continuation prefix where it applies
 * @param start   UTF-16 start in the encoded string, inclusive; {@code -1} for a special token
 * @param end     UTF-16 end in the encoded string, exclusive; {@code -1} for a special token
 * @param word    index of the pre-tokenized word (a run of letters, one punctuation mark, or one
 *                special-token string found in the text) the subword belongs to; {@code -1} for a
 *                special token
 * @param special true for {@code [CLS]} and {@code [SEP]} added around the sequence, which have no
 *                source text; a special-token string written in the text itself (a literal
 *                {@code [MASK]}) is matched as one subword with a span and is not special here,
 *                matching Hugging Face's {@code special_tokens_mask}
 */
public record Subword(int id, String piece, int start, int end, int word, boolean special) {

    /** Checks that special tokens have no span and that other spans are well formed. */
    public Subword {
        Objects.requireNonNull(piece, "piece");
        if (id < 0) {
            throw new IllegalArgumentException("negative id " + id);
        }
        if (special) {
            if (start != -1 || end != -1 || word != -1) {
                throw new IllegalArgumentException("a special token has no span or word");
            }
        } else if (start < 0 || end < start || word < 0) {
            throw new IllegalArgumentException("malformed subword span [" + start + "," + end + ") word " + word);
        }
    }

    /** A special token inserted around the sequence. */
    static Subword special(int id, String piece) {
        return new Subword(id, piece, -1, -1, -1, true);
    }

    /** True when the subword came from the encoded text and has a span. */
    public boolean hasSpan() {
        return !special;
    }
}
