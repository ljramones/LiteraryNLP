package org.dynamisengine.literarynlp.onnx;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.dynamisengine.literarynlp.source.Book;
import org.dynamisengine.literarynlp.source.Citation;
import org.dynamisengine.literarynlp.source.Citations;
import org.dynamisengine.literarynlp.source.Paragraph;
import org.dynamisengine.literarynlp.source.TextUnits;

/**
 * The model input for one string: subwords with their source spans, ready to become
 * {@code input_ids}, {@code attention_mask} and {@code token_type_ids}.
 *
 * @param text              the exact string that was encoded
 * @param subwords          {@code [CLS]}, the kept subwords, {@code [SEP]}
 * @param untruncatedLength how many subwords (special tokens included) the text needs without
 *                          truncation; larger than {@code subwords.size()} when the tail was cut
 */
public record Encoding(String text, List<Subword> subwords, int untruncatedLength) {

    /** Defensive copy and consistency check. */
    public Encoding {
        Objects.requireNonNull(text, "text");
        subwords = List.copyOf(subwords);
        if (untruncatedLength < subwords.size()) {
            throw new IllegalArgumentException("untruncated length " + untruncatedLength + " < " + subwords.size());
        }
    }

    /** Number of subwords, special tokens included. */
    public int size() {
        return subwords.size();
    }

    /** True when subwords past the maximum length were dropped. */
    public boolean truncated() {
        return untruncatedLength > subwords.size();
    }

    /** Vocabulary ids, a fresh array. */
    public long[] inputIds() {
        long[] ids = new long[subwords.size()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = subwords.get(i).id();
        }
        return ids;
    }

    /** Attention mask: all ones, since an encoding is never padded (padding is added per batch). */
    public long[] attentionMask() {
        long[] mask = new long[subwords.size()];
        java.util.Arrays.fill(mask, 1L);
        return mask;
    }

    /** Token type ids: all zero for a single sequence. */
    public long[] typeIds() {
        return new long[subwords.size()];
    }

    /** Vocabulary entries in order, for display and debugging. */
    public List<String> pieces() {
        List<String> pieces = new ArrayList<>(subwords.size());
        for (Subword s : subwords) {
            pieces.add(s.piece());
        }
        return List.copyOf(pieces);
    }

    /**
     * Cites the source text of one subword in a book paragraph.
     *
     * <p>The encoded string must be the paragraph text from {@code paragraphOffset} on (a whole
     * paragraph, or one sentence of it). The subword span is widened to the nearest valid citation
     * boundaries, so a combining mark, a surrogate pair or a CRLF pair is never split; the result is a
     * document offset, verified like any other citation.
     *
     * @param book            the book
     * @param paragraphId     paragraph the text was taken from
     * @param paragraphOffset UTF-16 offset of the encoded text within the paragraph
     * @param index           subword index in {@link #subwords()}
     * @return the exact passage behind the subword
     * @throws IllegalArgumentException if the subword is special or the text is not at that offset
     */
    public Citation citeSubword(Book book, String paragraphId, int paragraphOffset, int index) {
        Paragraph paragraph = book.paragraph(paragraphId)
                .orElseThrow(() -> new IllegalArgumentException("unknown paragraph " + paragraphId));
        String source = paragraph.text();
        if (paragraphOffset < 0 || !source.startsWith(text, paragraphOffset)) {
            throw new IllegalArgumentException("the encoded text is not at offset " + paragraphOffset
                    + " of paragraph " + paragraphId);
        }
        Subword subword = subwords.get(index);
        if (!subword.hasSpan()) {
            throw new IllegalArgumentException("subword " + index + " (" + subword.piece() + ") has no source text");
        }
        int start = paragraphOffset + subword.start();
        int end = paragraphOffset + subword.end();
        while (start > 0 && !TextUnits.isBoundary(source, start)) {
            start--;
        }
        while (end < source.length() && !TextUnits.isBoundary(source, end)) {
            end++;
        }
        return Citations.of(book, paragraphId, start, end);
    }
}
