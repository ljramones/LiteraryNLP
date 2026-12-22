package org.dynamisengine.literarynlp.text;

import java.util.List;

/**
 * One paragraph with its tokens, sentences and quotations.
 *
 * @param paragraphId paragraph identifier
 * @param chapterId   chapter identifier
 * @param globalIndex position of the paragraph in the book
 * @param text        exact paragraph text
 * @param tokens      tokens in order
 * @param sentences   sentences in order
 * @param quotes      quotations in order of opening
 * @param roles       quotation role of each token
 * @param quoteOf     index of the innermost quotation containing each token, or -1
 */
public record SegmentedParagraph(String paragraphId, String chapterId, int globalIndex, String text, List<Token> tokens,
                                 List<Sentence> sentences, List<QuoteSpan> quotes, QuoteDetector.Role[] roles,
                                 int[] quoteOf) {

    /** Defensive copies. */
    public SegmentedParagraph {
        tokens = List.copyOf(tokens);
        sentences = List.copyOf(sentences);
        quotes = List.copyOf(quotes);
        roles = roles.clone();
        quoteOf = quoteOf.clone();
    }

    /** Index of the innermost quotation containing the token, or -1 for narration. */
    public int quoteAt(int tokenIndex) {
        return quoteOf[tokenIndex];
    }

    /** True when the token is inside dialogue or a nested quotation (marks themselves count as inside). */
    public boolean inQuote(int tokenIndex) {
        return quoteOf[tokenIndex] >= 0;
    }

    /** The sentence containing a token. */
    public Sentence sentenceOf(int tokenIndex) {
        for (Sentence s : sentences) {
            if (tokenIndex >= s.tokenStart() && tokenIndex < s.tokenEnd()) {
                return s;
            }
        }
        throw new IndexOutOfBoundsException("token " + tokenIndex);
    }

    /** The token starting at a UTF-16 offset, or -1. */
    public int tokenStartingAt(int offset) {
        for (Token t : tokens) {
            if (t.start() == offset) {
                return t.index();
            }
            if (t.start() > offset) {
                break;
            }
        }
        return -1;
    }

    /** Role of a token as a quotation mark. */
    public QuoteDetector.Role role(int tokenIndex) {
        return roles[tokenIndex];
    }
}
