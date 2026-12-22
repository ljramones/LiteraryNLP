package org.dynamisengine.literarynlp.text;

/**
 * A quotation found in one paragraph. Offsets are UTF-16, half-open, relative to the paragraph.
 *
 * @param index             position among the paragraph's quotations, in order of opening
 * @param depth             0 for dialogue, 1 for a quotation inside dialogue, and so on
 * @param parent            index of the enclosing quotation, or -1
 * @param openToken         token index of the opening mark, or -1 when the quotation continues from the previous paragraph without one
 * @param closeToken        token index of the closing mark, or -1 when unclosed
 * @param start             start of the opening mark (or of the content)
 * @param end               end of the closing mark (or of the content)
 * @param contentStart      start of the quoted words
 * @param contentEnd        end of the quoted words
 * @param closed            whether a closing mark was found in this paragraph
 * @param continuesPrevious whether this quotation continues one left open in the previous paragraph
 * @param continuesNext     whether it stays open into the next paragraph, which opens with a quotation mark
 */
public record QuoteSpan(int index, int depth, int parent, int openToken, int closeToken, int start, int end,
                        int contentStart, int contentEnd, boolean closed, boolean continuesPrevious,
                        boolean continuesNext) {
}
